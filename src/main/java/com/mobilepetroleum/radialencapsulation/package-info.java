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
/**
 * Radial encapsulation Maven plugin.
 * <p>
 * Reports dependencies from a class to a class of a package which is neither its own package nor a parent package,
 * and optionally fails the build above a maximum number of violations.
 * </p>
 * <p>
 * Dependencies are read from compiled classes by a class file reader supporting every class file version up to
 * JDK 25: class references, field and method descriptors, and generic signatures.
 * </p>
 */
package com.mobilepetroleum.radialencapsulation;
