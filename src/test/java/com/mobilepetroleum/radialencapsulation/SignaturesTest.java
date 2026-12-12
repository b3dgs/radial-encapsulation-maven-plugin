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

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SignaturesTest {

    private static List<String> extract(String value) {
        List<String> names = new ArrayList<>();
        Signatures.extractClassNames(value, names);
        return names;
    }

    @Test
    void fieldDescriptors() {
        assertEquals(List.of(), extract("I"));
        assertEquals(List.of("java.lang.String"), extract("Ljava/lang/String;"));
        assertEquals(List.of("java.lang.String"), extract("[[Ljava/lang/String;"));
        assertEquals(List.of("a.B$C"), extract("La/B$C;"));
        assertEquals(List.of("Default"), extract("LDefault;"));
    }

    @Test
    void methodDescriptors() {
        assertEquals(List.of(), extract("()V"));
        assertEquals(List.of("a.B", "a.C", "a.D"), extract("(La/B;I[La/C;)La/D;"));
        assertEquals(List.of("a.B"), extract("([JLa/B;)[I"));
    }

    @Test
    void genericSignatures() {
        assertEquals(List.of("java.util.List", "a.B"), extract("Ljava/util/List<La/B;>;"));
        assertEquals(List.of("java.util.Map", "a.K", "a.V"), extract("Ljava/util/Map<+La/K;-La/V;>;"));
        assertEquals(List.of("java.util.List"), extract("Ljava/util/List<*>;"));
        assertEquals(List.of("a.Outer", "a.X", "a.Outer$Inner", "a.Y"), extract("La/Outer<La/X;>.Inner<La/Y;>;"));
        assertEquals(List.of(), extract("TT;"));
        assertEquals(List.of("a.B"), extract("[TT;La/B;"));
    }

    @Test
    void classSignatures() {
        assertEquals(List.of("java.lang.Object", "java.lang.Comparable", "a.B", "java.lang.Object", "a.I"),
                     extract("<T:Ljava/lang/Object;U::Ljava/lang/Comparable<TU;>;:La/B;>Ljava/lang/Object;La/I;"));
    }

    @Test
    void methodSignatures() {
        assertEquals(List.of("a.B", "java.util.List", "a.E"),
                     extract("<T:La/B;>(Ljava/util/List<-TT;>;)TT;^La/E;^TX;"));
        assertEquals(List.of("java.lang.Iterable"), extract("<S:TT;>()Ljava/lang/Iterable<TS;>;"));
    }

    @Test
    void invalidValues() {
        for (String value : new String[] {"", "Code", "LineNumberTable", "SourceFile", "Lfoo bar;", "La/B", "[", "(I",
                                          "(I)", "()VV", "java/lang/String", "La//B;", "L1a/B;", "Ljava/util/List<>;",
                                          "<T>V", "\u0001 + \u0001", "Hello world", "V"}) {
            assertTrue(extract(value).isEmpty(), value);
        }
    }

    @Test
    void invalidValueExtractsNothing() {
        // First type valid but whole value invalid
        assertEquals(List.of(), extract("La/B;Lc d;"));
        assertEquals(List.of(), extract("(La/B;)La/C"));
    }
}
