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

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StringPatternsTest {

    @Test
    void noExclusion() {
        assertTrue(StringPatterns.exclude().test("a.B"));
        assertTrue(StringPatterns.exclude((String[]) null).test("a.B"));
    }

    @Test
    void exclusions() {
        Predicate<String> pattern = StringPatterns.exclude(".*Factory", "a\\.internal\\..*");
        assertFalse(pattern.test("a.BFactory"));
        assertFalse(pattern.test("a.internal.C"));
        assertTrue(pattern.test("a.BFactory$Inner"));
        assertTrue(pattern.test("a.B"));
    }
}
