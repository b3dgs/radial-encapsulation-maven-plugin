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

import org.apache.maven.model.Build;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadialEncapsulationTest {

    @TempDir
    Path dir;

    private final List<String> infos = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private RadialEncapsulation mojo;

    @BeforeEach
    void setUp() {
        Build build = new Build();
        build.setOutputDirectory(dir.resolve("classes").toString());
        build.setTestOutputDirectory(dir.resolve("test-classes").toString());
        MavenProject project = new MavenProject();
        project.getModel().setBuild(build);

        mojo = new RadialEncapsulation();
        mojo.project = project;
        mojo.basePackage = "com.ex.app";
        mojo.includeTestSources = true;
        mojo.setLog(new SystemStreamLog() {
            @Override
            public void info(CharSequence content) {
                infos.add(content.toString());
            }

            @Override
            public void warn(CharSequence content) {
                warnings.add(content.toString());
            }
        });
    }

    private void compileFixtures() throws IOException {
        Map<String, String> main = new LinkedHashMap<>(Fixtures.MAIN);
        if (Fixtures.RELEASE >= 21) {
            main.putAll(Fixtures.MAIN_21);
        }
        Fixtures.compile(main, dir.resolve("src"), dir.resolve("classes"));
        Fixtures.compile(Fixtures.TEST, dir.resolve("test-src"), dir.resolve("test-classes"), dir.resolve("classes"));
    }

    private List<String> violations() {
        List<String> violations = new ArrayList<>();
        for (String info : infos) {
            if (info.contains(" -> ")) {
                violations.add(info);
            }
        }
        return violations;
    }

    private List<String> expectedViolations(boolean includeTests) {
        List<String> expected = new ArrayList<>();
        expected.add("com.ex.app.Api -> com.ex.app.impl.ApiImpl");
        if (includeTests) {
            expected.add("com.ex.app.AppTest -> com.ex.app.impl.ApiImpl");
        }
        expected.add("com.ex.app.impl.ApiImpl -> com.ex.app.other.Helper");
        expected.add("com.ex.app.impl.ApiImpl -> com.ex.app.other.Nested");
        if (Fixtures.RELEASE >= 21) {
            expected.add("com.ex.app.impl.Switcher -> com.ex.app.other.Helper");
        }
        expected.add("com.ex.app.other.Factory -> com.ex.app.impl.ApiImpl");
        return expected;
    }

    @Test
    void reportsViolations() throws Exception {
        compileFixtures();

        mojo.execute();

        List<String> expected = expectedViolations(true);
        assertEquals(expected, violations());
        assertEquals("Found " + expected.size() + " violations", infos.get(infos.size() - 1));
        assertTrue(warnings.isEmpty(), warnings::toString);
    }

    @Test
    void excludesTestSources() throws Exception {
        compileFixtures();
        mojo.includeTestSources = false;

        mojo.execute();

        assertEquals(expectedViolations(false), violations());
    }

    @Test
    void excludesClasses() throws Exception {
        compileFixtures();
        mojo.includeTestSources = false;
        // Nested classes are matched by their own name
        mojo.excludes = new String[] {".*Factory", ".*\\.impl\\.ApiImpl(\\$.*)?"};

        mojo.execute();

        List<String> expected = new ArrayList<>();
        if (Fixtures.RELEASE >= 21) {
            expected.add("com.ex.app.impl.Switcher -> com.ex.app.other.Helper");
        }
        assertEquals(expected, violations());
    }

    @Test
    void failsWhenMaxViolationsExceeded() throws Exception {
        compileFixtures();
        int count = expectedViolations(true).size();
        mojo.maxViolations = Integer.valueOf(count - 1);

        MojoExecutionException exception = assertThrows(MojoExecutionException.class, mojo::execute);
        assertEquals("Exceeded max violations. Max violations = " + (count - 1) + ", violations = " + count,
                     exception.getMessage());
    }

    @Test
    void passesWhenMaxViolationsReached() throws Exception {
        compileFixtures();
        mojo.maxViolations = Integer.valueOf(expectedViolations(true).size());

        mojo.execute();
    }

    @Test
    void missingDirectories() throws Exception {
        mojo.maxViolations = Integer.valueOf(0);

        mojo.execute();

        assertEquals(List.of("No violations found"), infos);
        assertEquals(2, warnings.size());
    }

    @Test
    void skip() throws Exception {
        compileFixtures();
        mojo.maxViolations = Integer.valueOf(0);
        mojo.skip = true;

        mojo.execute();

        assertEquals(List.of("Skipping radial encapsulation analysis"), infos);
    }

    @Test
    void invalidClassFile() throws Exception {
        java.nio.file.Files.createDirectories(dir.resolve("classes"));
        java.nio.file.Files.write(dir.resolve("classes").resolve("Broken.class"), new byte[] {1, 2, 3, 4});

        MojoExecutionException exception = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(exception.getMessage().contains("Broken.class"), exception.getMessage());
    }

    @Test
    void sameOrParentPackage() {
        assertTrue(RadialEncapsulation.isSameOrParent("a.b", "a.b"));
        assertTrue(RadialEncapsulation.isSameOrParent("a.b", "a.b.c"));
        assertTrue(RadialEncapsulation.isSameOrParent("a", "a.b.c"));
        assertTrue(RadialEncapsulation.isSameOrParent("", "a.b"));
        assertTrue(RadialEncapsulation.isSameOrParent("", ""));
        assertFalse(RadialEncapsulation.isSameOrParent("a.b", "a.bc"));
        assertFalse(RadialEncapsulation.isSameOrParent("a.b", "a"));
        assertFalse(RadialEncapsulation.isSameOrParent("a.b", "a.c"));
        assertFalse(RadialEncapsulation.isSameOrParent("a", ""));
    }

    @Test
    void accepts() {
        mojo.excludePattern = StringPatterns.exclude(".*Excluded");

        // Outside base package
        assertTrue(mojo.accepts("com.ex.app.A", "java.lang.String"));
        // Same package
        assertTrue(mojo.accepts("com.ex.app.a.A", "com.ex.app.a.B"));
        // Parent packages
        assertTrue(mojo.accepts("com.ex.app.a.b.A", "com.ex.app.a.B"));
        assertTrue(mojo.accepts("com.ex.app.a.b.A", "com.ex.app.B"));
        // Excluded
        assertTrue(mojo.accepts("com.ex.app.A", "com.ex.app.a.Excluded"));
        // Child package
        assertFalse(mojo.accepts("com.ex.app.A", "com.ex.app.a.B"));
        // Sibling package
        assertFalse(mojo.accepts("com.ex.app.a.A", "com.ex.app.b.B"));
        // Sibling package whose name starts with the name of the other one: not a parent
        assertFalse(mojo.accepts("com.ex.app.ab.A", "com.ex.app.a.B"));
        assertFalse(mojo.accepts("com.ex.app.a.A", "com.ex.app.ab.B"));
        // Package whose name starts with the base package name: outside the base package
        assertTrue(mojo.accepts("com.ex.app.A", "com.ex.application.a.B"));
        // Default package
        mojo.basePackage = "";
        assertTrue(mojo.accepts("A", "B"));
        assertFalse(mojo.accepts("A", "a.B"));
        assertTrue(mojo.accepts("a.A", "B"));
    }
}
