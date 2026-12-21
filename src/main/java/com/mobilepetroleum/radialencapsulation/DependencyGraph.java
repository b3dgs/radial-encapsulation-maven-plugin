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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Class dependency graph, built from compiled classes.
 * <p>
 * Nested classes are merged with their top level class: their dependencies are added to the top level class
 * dependencies, and dependencies to nested classes are reported as dependencies to their top level class.
 * </p>
 */
final class DependencyGraph {

    private static final String CLASS_EXTENSION = ".class";
    private static final List<String> ARCHIVE_EXTENSIONS = Arrays.asList(".zip", ".jar", ".war", ".ear");

    /**
     * Build the dependency graph of all classes found in the given locations.
     * <p>
     * Locations can be folders (searched recursively for class files, and for top level archives),
     * archives ({@code .zip}, {@code .jar}, {@code .war}, {@code .ear}) or class files.
     * </p>
     *
     * @param locations The locations to analyse.
     * @param filter The filter on fully qualified class names, classes not accepted are ignored.
     * @return The dependency graph.
     * @throws IOException If unable to read a location or a class file.
     */
    static DependencyGraph build(List<String> locations, Predicate<String> filter) throws IOException {
        List<ClassFile> classes = new ArrayList<>();
        for (String location : locations) {
            readLocation(location, classes);
        }

        // Module descriptors are not classes
        classes.removeIf(ClassFile::isModule);
        classes.removeIf(classFile -> !filter.test(classFile.getName()));
        classes.sort(Comparator.comparing(ClassFile::getName));

        Map<String, Set<String>> dependencies = new TreeMap<>();
        for (ClassFile classFile : classes) {
            String name = topLevel(classFile.getName());
            Set<String> current = dependencies.computeIfAbsent(name, key -> new LinkedHashSet<>());
            for (String dependency : classFile.getDependencies()) {
                String head = topLevel(dependency);
                if (!head.equals(name)) {
                    current.add(head);
                }
            }
        }
        return new DependencyGraph(dependencies);
    }

    /**
     * Get the top level class name of a class (merge nested classes with their top level class).
     *
     * @param name The class name.
     * @return The top level class name.
     */
    static String topLevel(String name) {
        int index = name.indexOf('$');
        return index >= 0 ? name.substring(0, index) : name;
    }

    private static void readLocation(String location, List<ClassFile> classes) throws IOException {
        File file = new File(location);
        if (file.isDirectory()) {
            readDirectory(file, classes);
            File[] archives = file.listFiles(DependencyGraph::isArchive);
            if (archives != null) {
                Arrays.sort(archives);
                for (File archive : archives) {
                    readArchive(archive, classes);
                }
            }
        } else if (isClass(file)) {
            classes.add(readClass(file));
        } else if (isArchive(file)) {
            readArchive(file, classes);
        } else {
            throw new IOException(location + " is an invalid file.");
        }
    }

    private static void readDirectory(File directory, List<ClassFile> classes) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) {
            throw new IOException("Unable to list directory " + directory);
        }
        Arrays.sort(children);
        for (File child : children) {
            if (child.isDirectory()) {
                readDirectory(child, classes);
            } else if (isClass(child)) {
                classes.add(readClass(child));
            }
        }
    }

    private static void readArchive(File archive, List<ClassFile> classes) throws IOException {
        try (ZipFile zip = new ZipFile(archive)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.isDirectory() && entry.getName().endsWith(CLASS_EXTENSION)) {
                    classes.add(readEntry(zip, entry));
                }
            }
        }
    }

    private static ClassFile readEntry(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream input = zip.getInputStream(entry)) {
            return ClassFile.read(input);
        } catch (IOException exception) {
            throw new IOException("Unable to read " + zip.getName() + "!" + entry.getName() + ": "
                                  + exception.getMessage(), exception);
        }
    }

    private static ClassFile readClass(File file) throws IOException {
        try (InputStream input = java.nio.file.Files.newInputStream(file.toPath())) {
            return ClassFile.read(input);
        } catch (IOException exception) {
            throw new IOException("Unable to read " + file + ": " + exception.getMessage(), exception);
        }
    }

    private static boolean isClass(File file) {
        return file.isFile() && file.getName().endsWith(CLASS_EXTENSION);
    }

    private static boolean isArchive(File file) {
        if (!file.isFile()) {
            return false;
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        for (String extension : ARCHIVE_EXTENSIONS) {
            if (name.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    private final Map<String, Set<String>> dependencies;

    private DependencyGraph(Map<String, Set<String>> dependencies) {
        this.dependencies = Collections.unmodifiableMap(dependencies);
    }

    /**
     * Get the analysed classes (top level classes only), sorted by name, with their dependencies.
     *
     * @return The analysed classes with their dependencies (top level classes only, without the class itself).
     */
    Map<String, Set<String>> getDependencies() {
        return dependencies;
    }
}
