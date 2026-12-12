/* 
 * Copyright MobilePetroleum
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * 
 *    http://www.apache.org/licenses/LICENSE-2.0
 * 
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.mobilepetroleum.radialencapsulation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassFileTest {

    @TempDir
    Path dir;

    private static ClassFile read(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            return ClassFile.read(input);
        }
    }

    /**
     * Parse every class of the running JDK, ensuring all constant pool entries of its class file version are
     * supported.
     */
    @Test
    void readsRunningJdkClasses() throws IOException {
        FileSystem jrt = FileSystems.getFileSystem(URI.create("jrt:/"));
        List<Path> classes = new ArrayList<>();
        for (String module : new String[] {"java.base", "java.desktop", "jdk.compiler"}) {
            try (Stream<Path> files = Files.walk(jrt.getPath("modules", module))) {
                files.filter(file -> file.toString().endsWith(".class")).forEach(classes::add);
            }
        }
        assertTrue(classes.size() > 1000);
        int modules = 0;
        for (Path file : classes) {
            ClassFile classFile = read(file);
            if (classFile.isModule()) {
                modules++;
            } else {
                String expected = file.toString()
                                      .replaceFirst("^/?modules/[^/]+/", "")
                                      .replaceFirst("\\.class$", "")
                                      .replace('/', '.');
                assertEquals(expected, classFile.getName());
            }
        }
        assertEquals(3, modules);
    }

    @Test
    void readsDependencies() throws IOException {
        Fixtures.compile(Fixtures.MAIN, dir.resolve("src"), dir.resolve("classes"));

        ClassFile api = read(dir.resolve("classes/com/ex/app/Api.class"));
        assertEquals("com.ex.app.Api", api.getName());
        assertFalse(api.isModule());
        assertTrue(api.getDependencies().contains("com.ex.app.impl.ApiImpl"));
        assertTrue(api.getDependencies().contains("com.ex.app.Api$Value"));
        assertFalse(api.getDependencies().contains("com.ex.app.Api"));

        ClassFile module = read(dir.resolve("classes/module-info.class"));
        assertTrue(module.isModule());
    }

    @Test
    void readsDynamicConstants() throws IOException {
        org.junit.jupiter.api.Assumptions.assumeTrue(Fixtures.RELEASE >= 21, "Requires JDK 21+");
        Map<String, String> sources = new java.util.LinkedHashMap<>(Fixtures.MAIN);
        sources.putAll(Fixtures.MAIN_21);
        Fixtures.compile(sources, dir.resolve("src"), dir.resolve("classes"));

        Path switcher = dir.resolve("classes/com/ex/app/impl/Switcher.class");
        assertTrue(containsTag(Files.readAllBytes(switcher), 17), "Fixture should contain a CONSTANT_Dynamic");
        Set<String> dependencies = read(switcher).getDependencies();
        assertTrue(dependencies.contains("com.ex.app.other.Helper"), dependencies::toString);
        assertTrue(dependencies.contains("com.ex.app.Api$Value"), dependencies::toString);
    }

    /** Rough check of the presence of a constant pool tag, using javap-like parsing of the constant pool. */
    private static boolean containsTag(byte[] bytes, int expected) throws IOException {
        java.io.DataInputStream data = new java.io.DataInputStream(new ByteArrayInputStream(bytes));
        data.readInt();
        data.readInt();
        int count = data.readUnsignedShort();
        for (int i = 1; i < count; i++) {
            int tag = data.readUnsignedByte();
            if (tag == expected) {
                return true;
            }
            switch (tag) {
                case 1:
                    data.readUTF();
                    break;
                case 7: case 8: case 16: case 19: case 20:
                    data.skipBytes(2);
                    break;
                case 15:
                    data.skipBytes(3);
                    break;
                case 5: case 6:
                    data.skipBytes(8);
                    i++;
                    break;
                default:
                    data.skipBytes(4);
                    break;
            }
        }
        return false;
    }

    @Test
    void invalidMagic() {
        IOException exception = assertThrows(IOException.class,
                                             () -> ClassFile.read(new ByteArrayInputStream(new byte[] {0, 0, 0, 0})));
        assertTrue(exception.getMessage().contains("magic"));
    }

    @Test
    void unsupportedConstant() {
        byte[] bytes = {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 99, 0, 2, 42};
        IOException exception = assertThrows(IOException.class, () -> ClassFile.read(new ByteArrayInputStream(bytes)));
        assertEquals("Unsupported constant pool tag 42 at index 1 (class file version 99.0)", exception.getMessage());
    }

    @Test
    void graphMergesNestedClassesAndReadsArchives() throws IOException {
        Fixtures.compile(Fixtures.MAIN, dir.resolve("src"), dir.resolve("classes"));

        // Move "other" package to an archive located in the classes directory
        Path other = dir.resolve("classes/com/ex/app/other");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(dir.resolve("classes/other.jar")));
             Stream<Path> files = Files.list(other)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                jar.putNextEntry(new ZipEntry("com/ex/app/other/" + file.getFileName()));
                jar.write(Files.readAllBytes(file));
                jar.closeEntry();
            }
        }
        try (Stream<Path> files = Files.list(other)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Files.delete(file);
            }
        }

        Map<String, Set<String>> graph = DependencyGraph.build(List.of(dir.resolve("classes").toString()),
                                                               name -> !name.endsWith("Helper"))
                                                        .getDependencies();

        assertEquals(List.of("com.ex.app.Api", "com.ex.app.Color", "com.ex.app.impl.ApiImpl",
                             "com.ex.app.other.Factory", "com.ex.app.other.Nested"),
                     new ArrayList<>(graph.keySet()));
        Set<String> apiImpl = graph.get("com.ex.app.impl.ApiImpl");
        assertTrue(apiImpl.contains("com.ex.app.other.Nested"), apiImpl::toString);
        assertTrue(apiImpl.contains("com.ex.app.other.Helper"), apiImpl::toString);
        assertTrue(apiImpl.contains("com.ex.app.Api"), apiImpl::toString);
        for (String dependency : apiImpl) {
            assertFalse(dependency.contains("$"), dependency);
        }
        assertFalse(graph.get("com.ex.app.Api").contains("com.ex.app.Api"));
    }

    @Test
    void invalidLocation() throws IOException {
        Path file = Files.createFile(dir.resolve("file.txt"));
        IOException exception = assertThrows(IOException.class,
                                             () -> DependencyGraph.build(List.of(file.toString()), name -> true));
        assertTrue(exception.getMessage().contains("file.txt"));
    }

    @Test
    void topLevel() {
        assertEquals("a.B", DependencyGraph.topLevel("a.B"));
        assertEquals("a.B", DependencyGraph.topLevel("a.B$C$1"));
    }
}
