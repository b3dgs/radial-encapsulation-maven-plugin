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

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Extract class names from field / method descriptors and generic signatures
 * (JVMS 4.3 and 4.7.9.1), as found in class file {@code CONSTANT_Utf8} entries.
 * <p>
 * Any string which is not a valid descriptor or signature (attribute names, member names, string literals...)
 * is ignored.
 * </p>
 */
final class Signatures {

    private static final String BASE_TYPES = "BCDFIJSZ";

    /**
     * Extract the class names referenced by a descriptor or a signature.
     * Nothing is extracted if the value is not a valid descriptor or signature.
     *
     * @param value The descriptor or signature.
     * @param classNames The extracted fully qualified class names (dot separated, nested classes with {@code $}).
     */
    static void extractClassNames(String value, Collection<String> classNames) {
        Signatures parser = new Signatures(value);
        if (parser.parse()) {
            classNames.addAll(parser.names);
        }
    }

    private final String value;
    private final List<String> names = new ArrayList<>();
    private int index;

    private Signatures(String value) {
        this.value = value;
    }

    /**
     * Parse any of class signature, method signature / descriptor, field signature / descriptor.
     *
     * @return {@code true} if valid and fully parsed, {@code false} else.
     */
    private boolean parse() {
        if (value.isEmpty()) {
            return false;
        }
        if (current() == '<' && !typeParameters()) {
            return false;
        }
        if (current() == '(') {
            return method();
        }
        // Field descriptor, field signature, or class signature (super class followed by interfaces)
        do {
            if (!javaType()) {
                return false;
            }
        } while (!end());
        return true;
    }

    private boolean method() {
        index++;
        while (current() != ')') {
            if (end() || !javaType()) {
                return false;
            }
        }
        index++;
        if (current() == 'V') {
            index++;
        } else if (!javaType()) {
            return false;
        }
        while (current() == '^') {
            index++;
            char c = current();
            if (c == 'L') {
                if (!classType()) {
                    return false;
                }
            } else if (c == 'T') {
                if (!typeVariable()) {
                    return false;
                }
            } else {
                return false;
            }
        }
        return end();
    }

    private boolean typeParameters() {
        index++;
        do {
            int colon = value.indexOf(':', index);
            if (colon <= index || !isIdentifier(value, index, colon)) {
                return false;
            }
            index = colon + 1;
            // Class bound (optional)
            if (current() != ':' && current() != '>' && !referenceType()) {
                return false;
            }
            // Interface bounds
            while (current() == ':') {
                index++;
                if (!referenceType()) {
                    return false;
                }
            }
        } while (!end() && current() != '>');
        if (current() != '>') {
            return false;
        }
        index++;
        return true;
    }

    private boolean javaType() {
        char c = current();
        if (BASE_TYPES.indexOf(c) >= 0 && c != 0) {
            index++;
            return true;
        }
        return referenceType();
    }

    private boolean referenceType() {
        char c = current();
        if (c == 'L') {
            return classType();
        } else if (c == 'T') {
            return typeVariable();
        } else if (c == '[') {
            index++;
            return javaType();
        }
        return false;
    }

    private boolean typeVariable() {
        index++;
        int semicolon = value.indexOf(';', index);
        if (semicolon <= index || !isIdentifier(value, index, semicolon)) {
            return false;
        }
        index = semicolon + 1;
        return true;
    }

    private boolean classType() {
        index++;
        int start = index;
        skipName();
        if (index == start || !isQualifiedName(start, index)) {
            return false;
        }
        String name = value.substring(start, index).replace('/', '.');
        names.add(name);
        if (current() == '<' && !typeArguments()) {
            return false;
        }
        // Nested classes of parameterized types: Lpkg/Outer<TT;>.Inner;
        while (current() == '.') {
            index++;
            start = index;
            skipName();
            if (index == start || !isIdentifier(value, start, index)) {
                return false;
            }
            name = name + '$' + value.substring(start, index);
            names.add(name);
            if (current() == '<' && !typeArguments()) {
                return false;
            }
        }
        if (current() != ';') {
            return false;
        }
        index++;
        return true;
    }

    private boolean typeArguments() {
        index++;
        do {
            char c = current();
            if (c == '*') {
                index++;
            } else {
                if (c == '+' || c == '-') {
                    index++;
                }
                if (!referenceType()) {
                    return false;
                }
            }
        } while (!end() && current() != '>');
        if (current() != '>') {
            return false;
        }
        index++;
        return true;
    }

    private void skipName() {
        while (!end()) {
            char c = current();
            if (c == ';' || c == '<' || c == '.' || c == '>') {
                return;
            }
            index++;
        }
    }

    private boolean isQualifiedName(int start, int end) {
        int segment = start;
        for (int i = start; i <= end; i++) {
            if (i == end || value.charAt(i) == '/') {
                if (!isIdentifier(value, segment, i)) {
                    return false;
                }
                segment = i + 1;
            }
        }
        return true;
    }

    private static boolean isIdentifier(String value, int start, int end) {
        if (start >= end || !Character.isJavaIdentifierStart(value.charAt(start))) {
            return false;
        }
        for (int i = start + 1; i < end; i++) {
            if (!Character.isJavaIdentifierPart(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private char current() {
        return index < value.length() ? value.charAt(index) : 0;
    }

    private boolean end() {
        return index >= value.length();
    }
}
