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

import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Compile test fixtures with the running JDK, targeting its own release, in order to produce class files using
 * the latest class file format and constant pool entries.
 */
final class Fixtures {

    /** Running JDK feature release. */
    static final int RELEASE = Runtime.version().feature();

    /**
     * Fixture project, using features available since Java 17 (module, sealed types, records, switch expressions).
     */
    static final Map<String, String> MAIN = sources(
        "module-info.java",
        "module fixture { exports com.ex.app; provides com.ex.app.Api with com.ex.app.impl.ApiImpl; }",
        "com/ex/app/Api.java",
        "package com.ex.app;\n"
        + "public sealed interface Api permits com.ex.app.impl.ApiImpl, Api.Value {\n"
        + "    record Value(int value) implements Api { }\n"
        + "}",
        "com/ex/app/Color.java",
        "package com.ex.app;\n"
        + "public enum Color { RED, GREEN }",
        "com/ex/app/impl/ApiImpl.java",
        "package com.ex.app.impl;\n"
        + "import com.ex.app.Api;\n"
        + "import com.ex.app.Color;\n"
        + "public final class ApiImpl implements Api {\n"
        + "    static int code(Color color) { return switch (color) { case RED -> 1; case GREEN -> 2; }; }\n"
        + "    Runnable task = () -> com.ex.app.other.Helper.help();\n"
        + "    static String text() { return \"\"\"\n"
        + "        text\"\"\" + code(Color.RED); }\n"
        + "    static final class Inner { com.ex.app.other.Nested nested; }\n"
        + "}",
        "com/ex/app/other/Helper.java",
        "package com.ex.app.other;\n"
        + "public final class Helper { public static void help() { } }",
        "com/ex/app/other/Nested.java",
        "package com.ex.app.other;\n"
        + "public final class Nested { }",
        "com/ex/app/other/Factory.java",
        "package com.ex.app.other;\n"
        + "public final class Factory { public static com.ex.app.Api create() { return new com.ex.app.impl.ApiImpl(); } }");

    /**
     * Fixture using features available since Java 21 (pattern matching for switch, qualified enum constants
     * as case labels, compiled to dynamic constants).
     */
    static final Map<String, String> MAIN_21 = sources(
        "com/ex/app/impl/Switcher.java",
        "package com.ex.app.impl;\n"
        + "import com.ex.app.Api;\n"
        + "public final class Switcher {\n"
        + "    static int code(Object o) {\n"
        + "        return switch (o) {\n"
        + "            case com.ex.app.Color.RED -> 1;\n"
        + "            case Api.Value(int value) when value > 0 -> value;\n"
        + "            case com.ex.app.other.Helper helper -> 2;\n"
        + "            default -> 0;\n"
        + "        };\n"
        + "    }\n"
        + "}");

    /**
     * Fixture test classes.
     */
    static final Map<String, String> TEST = sources(
        "com/ex/app/AppTest.java",
        "package com.ex.app;\n"
        + "class AppTest { Object api = new com.ex.app.impl.ApiImpl(); }");

    private Fixtures() {
    }

    private static Map<String, String> sources(String... pathAndContent) {
        Map<String, String> sources = new LinkedHashMap<>();
        for (int i = 0; i < pathAndContent.length; i += 2) {
            sources.put(pathAndContent[i], pathAndContent[i + 1]);
        }
        return sources;
    }

    /**
     * Compile sources for the running JDK release.
     *
     * @param sources The sources (relative path to content).
     * @param sourceDir The source directory.
     * @param outputDir The output directory.
     * @param classpath The classpath entries.
     * @throws IOException If error.
     */
    static void compile(Map<String, String> sources, Path sourceDir, Path outputDir, Path... classpath)
        throws IOException {
        List<Path> files = new ArrayList<>();
        for (Map.Entry<String, String> source : sources.entrySet()) {
            Path file = sourceDir.resolve(source.getKey());
            Files.createDirectories(file.getParent());
            Files.write(file, source.getValue().getBytes(StandardCharsets.UTF_8));
            files.add(file);
        }
        Files.createDirectories(outputDir);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "A JDK is required to run tests");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, null,
                                                                               StandardCharsets.UTF_8)) {
            List<String> options = new ArrayList<>(Arrays.asList("--release", String.valueOf(RELEASE),
                                                                 "-proc:none",
                                                                 "-d", outputDir.toString()));
            if (classpath.length > 0) {
                options.add("-classpath");
                options.add(String.join(java.io.File.pathSeparator,
                                        Arrays.stream(classpath).map(Path::toString).toArray(String[]::new)));
            }
            boolean success = compiler.getTask(null, manager, diagnostics, options, null,
                                               manager.getJavaFileObjectsFromPaths(files))
                                      .call()
                                      .booleanValue();
            assertTrue(success, () -> "Fixture compilation failed: " + diagnostics.getDiagnostics());
        }
    }
}
