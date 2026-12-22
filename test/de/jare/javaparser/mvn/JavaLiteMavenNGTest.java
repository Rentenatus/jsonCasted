/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.mvn;

import de.jare.javaparser.lite.JavaLiteProjectService;
import de.jare.javaparser.lite.LiteProject;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the mvn lane (jc docs/concepts/lite-parse-model.md, step 9): {@link MavenPomReader} reads a
 * pom.xml (JDK DOM, no external parser) with property substitution, and
 * {@link JavaLiteProjectService#loadMavenProject} loads sources + dependency jars from ~/.m2 into one
 * indexed {@link LiteProject} — the server's full view of a Maven project.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteMavenNGTest {

    private static Path jcPom() {
        for (String base : new String[]{".", "..", "../.."}) {
            final Path p = Path.of(base, "pom.xml");
            if (Files.isRegularFile(p)) {
                return p;
            }
        }
        throw new AssertionError("jc pom.xml not found from working dir");
    }

    @Test
    public void readsJcPomWithPropertySubstitution() throws Exception {
        final PomInfo pom = MavenPomReader.read(jcPom());
        assertEquals(pom.coordinates(), "de.jare.jsoncasted:jsoncasted:1.1.2");
        assertEquals(pom.getPackaging(), "jar");
        assertEquals(pom.getProperties().get("testng.version"), "7.10.2");
        assertEquals(pom.getDependencies().size(), 1);
        final PomDependency testng = pom.getDependencies().get(0);
        assertEquals(testng.getGroupId(), "org.testng");
        assertEquals(testng.getArtifactId(), "testng");
        assertEquals(testng.getVersion(), "7.10.2", "${testng.version} substituted");
        assertEquals(testng.getScope(), "test");
        assertEquals(testng.m2JarPath(), "org/testng/testng/7.10.2/testng-7.10.2.jar");
    }

    @Test
    public void loadMavenProjectMergesSourcesAndDependencyJars() throws Exception {
        final LiteProject p = JavaLiteProjectService.loadMavenProject(jcPom(), true);
        assertEquals(p.getName(), "de.jare.jsoncasted:jsoncasted:1.1.2");
        // own sources loaded
        assertNotNull(p.byFqn("de.jare.jsoncasted.gen.engine.GeneratorEngine"), "jc sources in the project");
        // testng dependency jar loaded from ~/.m2 at signature level
        assertNotNull(p.byFqn("org.testng.annotations.Test"), "testng classes in the project");
        assertTrue(p.getUnits().size() > 300, "sources + jar classes merged: " + p.getUnits().size());
        assertTrue(p.getWarnings().isEmpty(), "no warnings expected (testng in m2): " + p.getWarnings());
        // cross-resolve: jar type resolvable by FQN and by simple name in the merged project
        assertSame(p.resolveType("org.testng.annotations.Test", null), p.byFqn("org.testng.annotations.Test"));
        assertSame(p.resolveType("Test", null), p.byFqn("org.testng.annotations.Test"),
                "unique simple name resolves without a unit context");
    }

    @Test
    public void testScopeSkippedUnlessRequested() throws Exception {
        final LiteProject p = JavaLiteProjectService.loadMavenProject(jcPom(), false);
        assertNull(p.byFqn("org.testng.annotations.Test"), "test-scoped dep not loaded without the flag");
        assertNull(p.byFqn("de.jare.jsoncasted.gen.engine.GeneratorKeyWiringNGTest"), "test sources not loaded");
        assertNotNull(p.byFqn("de.jare.jsoncasted.gen.engine.GeneratorEngine"), "sources still loaded");
    }

    @Test
    public void testStructureLoadsWithTestScope() throws Exception {
        final PomInfo pom = MavenPomReader.read(jcPom());
        assertNotNull(pom.getTestSourceDirectory(), "testSourceDirectory read from jc pom");

        final LiteProject p = JavaLiteProjectService.loadMavenProject(jcPom(), true);
        // test tree loaded (jc keeps tests in <basedir>/test, not src/test/java)
        assertNotNull(p.byFqn("de.jare.jsoncasted.gen.engine.GeneratorKeyWiringNGTest"), "test class indexed");
        assertNotNull(p.byFile("test/de/jare/jsoncasted/gen/engine/GeneratorKeyWiringNGTest.java"), "test file unit");
        // a test unit's import of a test-scoped jar type resolves in the merged project
        final var testUnit = p.byFile("test/de/jare/jsoncasted/gen/engine/GeneratorKeyWiringNGTest.java");
        assertSame(p.resolveType("Test", testUnit), p.byFqn("org.testng.annotations.Test"),
                "test unit resolves org.testng...Test via its import against the testng jar");
        System.out.println("[lite-mvn] units=" + p.getUnits().size() + " warnings=" + p.getWarnings().size());
    }
}
