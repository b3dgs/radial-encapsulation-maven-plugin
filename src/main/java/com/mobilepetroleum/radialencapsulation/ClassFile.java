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
