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

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static com.mobilepetroleum.radialencapsulation.StringPatterns.exclude;
import static org.apache.maven.plugins.annotations.LifecyclePhase.PROCESS_CLASSES;

/**
 * Radial encapsulation mojo implementation.
 * <p>
 * Report each dependency from a class to a class of a package which is neither its own package nor one of its
 * parent packages, and optionally fail the build if too many violations are found.
 * </p>
 */
@Mojo(name = "radial-encapsulation", defaultPhase = PROCESS_CLASSES, threadSafe = true)
public class RadialEncapsulation extends AbstractMojo {

    /**
     * The current project.
     */
    @Parameter(defaultValue = "${project}", readonly = true)
    MavenProject project;

    /**
     * Analyse test classes.
     */
    @Parameter(property = "includeTestSources", defaultValue = "true")
    boolean includeTestSources;

    /**
     * Exclude classes from analysis. Regular expressions on fully qualified class names.
     */
    @Parameter(property = "excludes")
    String[] excludes = new String[0];

    /**
     * Analyse classes from this package.
     */
    @Parameter(property = "basePackage", required = true)
    String basePackage;

    /**
     * If specified, fail the build if more violations are found.
     */
    @Parameter(property = "maxViolations")
    Integer maxViolations;

    /**
     * Skip execution.
     */
    @Parameter(property = "radial-encapsulation.skip", defaultValue = "false")
    boolean skip;

    Predicate<String> excludePattern;

    @Override
    public void execute() throws MojoExecutionException {
        if (skip) {
            getLog().info("Skipping radial encapsulation analysis");
            return;
        }

        excludePattern = exclude(excludes);

        List<String> dirs = new ArrayList<>();
        dirs.add(project.getBuild().getOutputDirectory());

        if (includeTestSources) {
            dirs.add(project.getBuild().getTestOutputDirectory());
        }

        dirs = Files.removeMissingFiles(dirs, getLog());

        DependencyGraph graph;
        try {
            graph = DependencyGraph.build(dirs, excludePattern);
        } catch (IOException exception) {
            throw new MojoExecutionException("Unable to analyse classes: " + exception.getMessage(), exception);
        }

        int violations = 0;
        for (Map.Entry<String, Set<String>> entry : graph.getDependencies().entrySet()) {
            String inspectedType = entry.getKey();
            for (String dependencyType : entry.getValue()) {
                if (!accepts(inspectedType, dependencyType)) {
                    getLog().info(inspectedType + " -> " + dependencyType);
                    violations++;
                }
            }
        }

        if (violations == 0) {
            getLog().info("No violations found");
        } else {
            getLog().info("Found " + violations + " violations");
        }

        if (maxViolations != null && violations > maxViolations.intValue()) {
            throw new MojoExecutionException("Exceeded max violations. Max violations = " + maxViolations
                                             + ", violations = " + violations);
        }
    }

    /**
     * Check if a dependency respects radial encapsulation: the dependency is outside the analysed package, is
     * excluded, or its package is the package of the dependent class or one of its parent packages.
     *
     * @param base The dependent class.
     * @param dependency The dependency class.
     * @return {@code true} if accepted, {@code false} if violation.
     */
    boolean accepts(String base, String dependency) {
        String dependencyPackage = packageOf(dependency);
        if (!isSameOrParent(basePackage, dependencyPackage) || !excludePattern.test(dependency)) {
            return true;
        }
        return isSameOrParent(dependencyPackage, packageOf(base));
    }

    /**
     * Check if a package is another package or one of its parents. Whole package names are compared:
     * {@code a.b} is a parent of {@code a.b.c}, not of {@code a.bc}.
     *
     * @param parent The expected same or parent package (empty for the default package, parent of all).
     * @param child The package to check.
     * @return {@code true} if same or parent package, {@code false} else.
     */
    static boolean isSameOrParent(String parent, String child) {
        return parent.isEmpty() || child.equals(parent) || child.startsWith(parent + '.');
    }

    private static String packageOf(String className) {
        int index = className.lastIndexOf('.');
        return index < 0 ? "" : className.substring(0, index);
    }
}
