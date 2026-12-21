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

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Minimal class file reader extracting the classes referenced by a compiled class.
 * <p>
 * Only the constant pool and the class name are read, so the reader does not depend on the class file
 * version: it understands every constant pool entry defined up to the latest JDK (Java SE 25 at the time
 * of writing, the set of constant pool tags being unchanged since Java SE 11).
 * </p>
 * <p>
 * References are extracted from {@code CONSTANT_Class} entries and from {@code CONSTANT_Utf8} entries
 * which are valid field / method descriptors or generic signatures.
 * </p>
 */
final class ClassFile {

    private static final int MAGIC = 0xCAFEBABE;
    private static final int ACC_MODULE = 0x8000;

    private static final int CONSTANT_UTF8 = 1;
    private static final int CONSTANT_INTEGER = 3;
    private static final int CONSTANT_FLOAT = 4;
    private static final int CONSTANT_LONG = 5;
    private static final int CONSTANT_DOUBLE = 6;
    private static final int CONSTANT_CLASS = 7;
    private static final int CONSTANT_STRING = 8;
    private static final int CONSTANT_FIELDREF = 9;
    private static final int CONSTANT_METHODREF = 10;
    private static final int CONSTANT_INTERFACE_METHODREF = 11;
    private static final int CONSTANT_NAME_AND_TYPE = 12;
    private static final int CONSTANT_METHOD_HANDLE = 15;
    private static final int CONSTANT_METHOD_TYPE = 16;
    private static final int CONSTANT_DYNAMIC = 17;
    private static final int CONSTANT_INVOKE_DYNAMIC = 18;
    private static final int CONSTANT_MODULE = 19;
    private static final int CONSTANT_PACKAGE = 20;

    private final String name;
    private final boolean module;
    private final Set<String> dependencies;

    private ClassFile(String name, boolean module, Set<String> dependencies) {
        this.name = name;
        this.module = module;
        this.dependencies = Collections.unmodifiableSet(dependencies);
    }

    /**
     * Read a class file.
     *
     * @param input The class file content (not closed).
     * @return The class file data.
     * @throws IOException If not a valid class file.
     */
    static ClassFile read(InputStream input) throws IOException {
        DataInputStream data = new DataInputStream(input);
        if (data.readInt() != MAGIC) {
            throw new IOException("Not a class file (invalid magic number)");
        }
        int minor = data.readUnsignedShort();
        int major = data.readUnsignedShort();
        ConstantPool pool = ConstantPool.read(data, major + "." + minor);

        int accessFlags = data.readUnsignedShort();
        int thisClass = data.readUnsignedShort();
        String name = pool.className(thisClass);
        if (name == null) {
            throw new IOException("Invalid this_class index " + thisClass);
        }
        Set<String> dependencies = pool.referencedClasses();
        dependencies.remove(name);

        return new ClassFile(name, (accessFlags & ACC_MODULE) != 0, dependencies);
    }

    /**
     * The part of the constant pool the reader needs: the texts and the class entries.
     */
    private static final class ConstantPool {

        /** Text of each {@code CONSTANT_Utf8} entry, {@code null} for other entries. */
        private final String[] utf8;
        /** Name index of each {@code CONSTANT_Class} entry, 0 for other entries. */
        private final int[] classNameIndexes;

        private ConstantPool(int count) {
            utf8 = new String[count];
            classNameIndexes = new int[count];
        }

        /**
         * Read the constant pool.
         *
         * @param data The class file content, at the constant pool count.
         * @param version The class file version, for the error messages.
         * @return The constant pool.
         * @throws IOException If an entry is unknown or the content is truncated.
         */
        static ConstantPool read(DataInputStream data, String version) throws IOException {
            int count = data.readUnsignedShort();
            ConstantPool pool = new ConstantPool(count);
            int index = 1;
            while (index < count) {
                index += pool.readEntry(data, index, version);
            }
            return pool;
        }

        /**
         * Read one entry.
         *
         * @return The number of indexes the entry takes: 2 for the eight-byte constants, 1 for the others.
         */
        private int readEntry(DataInputStream data, int index, String version) throws IOException {
            int tag = data.readUnsignedByte();
            switch (tag) {
                case CONSTANT_UTF8 -> utf8[index] = data.readUTF();
                case CONSTANT_CLASS -> classNameIndexes[index] = data.readUnsignedShort();
                case CONSTANT_STRING, CONSTANT_METHOD_TYPE, CONSTANT_MODULE, CONSTANT_PACKAGE ->
                    data.readUnsignedShort();
                case CONSTANT_METHOD_HANDLE -> {
                    data.readUnsignedByte();
                    data.readUnsignedShort();
                }
                case CONSTANT_INTEGER, CONSTANT_FLOAT, CONSTANT_FIELDREF, CONSTANT_METHODREF,
                     CONSTANT_INTERFACE_METHODREF, CONSTANT_NAME_AND_TYPE, CONSTANT_DYNAMIC, CONSTANT_INVOKE_DYNAMIC ->
                    data.readInt();
                case CONSTANT_LONG, CONSTANT_DOUBLE -> {
                    data.readLong();
                    return 2;
                }
                default -> throw new IOException("Unsupported constant pool tag " + tag + " at index " + index
                                                 + " (class file version " + version + ")");
            }
            return 1;
        }

        /**
         * Get the class name (dot separated) of a {@code CONSTANT_Class} entry.
         *
         * @param index The index of the entry.
         * @return The class name, {@code null} if the index does not name a class entry.
         */
        String className(int index) {
            return index > 0 && index < classNameIndexes.length ? classNameAt(classNameIndexes[index]) : null;
        }

        /**
         * Get the classes the constant pool references: its class entries, and the classes of its texts which
         * are descriptors or signatures.
         *
         * @return The referenced classes (dot separated), in constant pool order.
         */
        Set<String> referencedClasses() {
            Set<String> classes = new LinkedHashSet<>();
            for (int i = 1; i < utf8.length; i++) {
                if (classNameIndexes[i] > 0) {
                    String name = classNameAt(classNameIndexes[i]);
                    if (name != null && !name.startsWith("[")) {
                        classes.add(name);
                    }
                } else if (utf8[i] != null) {
                    Signatures.extractClassNames(utf8[i], classes);
                }
            }
            return classes;
        }

        /**
         * Get the class name (dot separated) held by a text.
         * Array of objects are resolved to their component type, array of primitives are kept as is.
         */
        private String classNameAt(int index) {
            if (index <= 0 || index >= utf8.length || utf8[index] == null) {
                return null;
            }
            String result = utf8[index].replace('/', '.');
            if (result.startsWith("[")) {
                int start = result.indexOf('L');
                if (start > 0 && result.endsWith(";")) {
                    result = result.substring(start + 1, result.length() - 1);
                }
            }
            return result;
        }
    }

    /**
     * Get the fully qualified class name (dot separated).
     *
     * @return The class name.
     */
    String getName() {
        return name;
    }

    /**
     * Check if the class file is a module descriptor ({@code module-info.class}).
     *
     * @return {@code true} if module descriptor, {@code false} else.
     */
    boolean isModule() {
        return module;
    }

    /**
     * Get the referenced classes (dot separated, without the class itself).
     *
     * @return The referenced classes, in constant pool order.
     */
    Set<String> getDependencies() {
        return dependencies;
    }
}
