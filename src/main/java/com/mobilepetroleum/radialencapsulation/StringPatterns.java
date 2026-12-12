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

import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Class name patterns.
 */
final class StringPatterns {

    private StringPatterns() {
    }

    /**
     * Create a filter rejecting strings fully matching any of the given regular expressions.
     *
     * @param excludes The regular expressions to exclude ({@code null} accepted).
     * @return The filter, accepting strings not matching any exclusion.
     */
    static Predicate<String> exclude(String... excludes) {
        if (excludes == null) {
            return string -> true;
        }
        Pattern[] patterns = new Pattern[excludes.length];
        for (int i = 0; i < excludes.length; i++) {
            patterns[i] = Pattern.compile(excludes[i]);
        }
        return new Exclude(patterns);
    }

    /**
     * Filter rejecting strings fully matching any of the patterns.
     */
    static final class Exclude implements Predicate<String> {

        private final Pattern[] excludes;

        Exclude(Pattern[] excludes) {
            this.excludes = excludes.clone();
        }

        @Override
        public boolean test(String string) {
            for (Pattern exclude : excludes) {
                if (exclude.matcher(string).matches()) {
                    return false;
                }
            }
            return true;
        }
    }
}
