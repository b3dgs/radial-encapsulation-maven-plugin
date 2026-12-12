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

        int count = data.readUnsignedShort();
        String[] utf8 = new String[count];
        // Name index of each CONSTANT_Class entry, 0 for other entries
        int[] classNameIndexes = new int[count];

        for (int i = 1; i < count; i++) {
            int tag = data.readUnsignedByte();
            switch (tag) {
                case CONSTANT_UTF8:
                    utf8[i] = data.readUTF();
                    break;
                case CONSTANT_CLASS:
                    classNameIndexes[i] = data.readUnsignedShort();
                    break;
                case CONSTANT_STRING:
                case CONSTANT_METHOD_TYPE:
                case CONSTANT_MODULE:
                case CONSTANT_PACKAGE:
                    data.readUnsignedShort();
                    break;
                case CONSTANT_METHOD_HANDLE:
                    data.readUnsignedByte();
                    data.readUnsignedShort();
                    break;
                case CONSTANT_INTEGER:
                case CONSTANT_FLOAT:
                case CONSTANT_FIELDREF:
                case CONSTANT_METHODREF:
                case CONSTANT_INTERFACE_METHODREF:
                case CONSTANT_NAME_AND_TYPE:
                case CONSTANT_DYNAMIC:
                case CONSTANT_INVOKE_DYNAMIC:
                    data.readInt();
                    break;
                case CONSTANT_LONG:
                case CONSTANT_DOUBLE:
                    data.readLong();
                    // Eight-byte constants take two entries
                    i++;
                    break;
                default:
                    throw new IOException("Unsupported constant pool tag " + tag + " at index " + i
                                          + " (class file version " + major + "." + minor + ")");
            }
        }

        int accessFlags = data.readUnsignedShort();
        int thisClass = data.readUnsignedShort();
        String name = thisClass > 0 && thisClass < count ? className(utf8, classNameIndexes[thisClass]) : null;
        if (name == null) {
            throw new IOException("Invalid this_class index " + thisClass);
        }

        Set<String> dependencies = new LinkedHashSet<>();
        for (int i = 1; i < count; i++) {
            if (classNameIndexes[i] > 0) {
                String dependency = className(utf8, classNameIndexes[i]);
                if (dependency != null && !dependency.startsWith("[")) {
                    dependencies.add(dependency);
                }
            } else if (utf8[i] != null) {
                Signatures.extractClassNames(utf8[i], dependencies);
            }
        }
        dependencies.remove(name);

        return new ClassFile(name, (accessFlags & ACC_MODULE) != 0, dependencies);
    }

    /**
     * Get the class name (dot separated) of a class constant name.
     * Array of objects are resolved to their component type, array of primitives are kept as is.
     */
    private static String className(String[] utf8, int index) {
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
