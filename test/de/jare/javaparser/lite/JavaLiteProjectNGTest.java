/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.nio.file.Files;
import java.nio.file.Path;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of whole-project loading (jc docs/concepts/lite-parse-model.md): a multi-package source tree
 * loads into one {@link LiteProject} with file/package/FQN/simple-name indexes, cross-file type
 * references resolve, broken files become recovery errors without failing the load — and the jc
 * source tree itself loads completely (smoke/guard test).
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteProjectNGTest {

    private static Path writeTree(Path root) throws Exception {
        final Path a = root.resolve("src/main/java/com/acme/core");
        final Path b = root.resolve("src/main/java/com/acme/util");
        Files.createDirectories(a);
        Files.createDirectories(b);
        Files.writeString(a.resolve("Engine.java"), """
                package com.acme.core;
                import com.acme.util.Helper;
                public class Engine {
                    private Helper helper;
                    public Helper getHelper() { return helper; }
                }
                """);
        Files.writeString(a.resolve("Broken.java"), "package com.acme.core;\nclass Broken {\n    void m( {\n}\n");
        Files.writeString(b.resolve("Helper.java"), """
                package com.acme.util;
                public class Helper {
                    public int answer() { return 42; }
                }
                """);
        return root.resolve("src/main/java");
    }

    @Test
    public void loadsMultiPackageTreeIntoIndexedProject() throws Exception {
        final Path root = Files.createTempDirectory("liteproj");
        final Path src = writeTree(root);
        final LiteProject p = JavaLiteProjectService.loadProject(src, "demo");

        assertEquals(p.getUnits().size(), 3, "all three files loaded");
        assertNotNull(p.byFile("com/acme/core/Engine.java"));
        assertEquals(p.byFile("com/acme/core/Engine.java").getSourceFile(), "com/acme/core/Engine.java");
        assertEquals(p.byPackage("com.acme.core").size(), 2);
        assertEquals(p.byPackage("com.acme.util").size(), 1);
        assertNotNull(p.byFqn("com.acme.core.Engine"));
        assertNotNull(p.byFqn("com.acme.util.Helper"));
        assertEquals(p.bySimpleName("Helper").size(), 1);

        // broken file: recovery error inside its unit, load not failed
        final LiteCompilationUnit broken = p.byFile("com/acme/core/Broken.java");
        assertTrue(!broken.getErrors().isEmpty() || !broken.getTypes().get(0).getErrors().isEmpty(),
                "broken file carries error nodes");
        assertTrue(p.totalErrors() >= 1);

        // cross-file reference resolution: Engine's field type Helper via import
        final LiteCompilationUnit engine = p.byFile("com/acme/core/Engine.java");
        final FieldDecl helperField = engine.getTypes().get(0).getFields().get(0);
        assertEquals(helperField.getType(), "Helper");
        assertSame(p.resolveType(helperField.getType(), engine), p.byFqn("com.acme.util.Helper"),
                "simple name resolved via the unit's import");
        assertSame(p.resolveType("com.acme.core.Engine", null), p.byFqn("com.acme.core.Engine"), "FQN direct");
        assertNull(p.resolveType("NoSuchType", engine));
    }

    @Test
    public void jcAndJceSourceTreesLoadAndCrossResolve() throws Exception {
        final Path jcSrc = findSrc(".");
        final Path jceSrc = findSrc("../git_jsonCasted_edit");
        assertNotNull(jcSrc, "jc src");
        assertNotNull(jceSrc, "jce src");

        final LiteProject jc = JavaLiteProjectService.loadProject(jcSrc, "jsonCasted");
        final LiteProject jce = JavaLiteProjectService.loadProject(jceSrc, "jsonCasted-edit");

        final long jcFiles = Files.walk(jcSrc).filter(p -> p.toString().endsWith(".java")).count();
        final long jceFiles = Files.walk(jceSrc).filter(p -> p.toString().endsWith(".java")).count();
        assertEquals(jc.getUnits().size(), (int) jcFiles);
        assertEquals(jce.getUnits().size(), (int) jceFiles);
        assertNotNull(jc.byFqn("de.jare.jsoncasted.gen.engine.GeneratorEngine"), "jc type indexed");
        assertNotNull(jc.byFqn("de.jare.javaparser.lite.JavaLiteParserService"), "lite parser itself indexed");
        assertNotNull(jce.byFqn("de.jare.jsoncasted.editor.core.EditNode"), "jce type indexed");

        // merge both source trees into one project (what the server holds for a jce workspace)
        for (LiteCompilationUnit u : jce.getUnits()) {
            jc.addUnit(u, "jce/" + u.getSourceFile());
        }
        // a jce unit references a jc type via import — resolve across the merged project
        final LiteCompilationUnit someJceUnit = jce.getUnits().stream()
                .filter(u -> u.getImports().stream().anyMatch(i -> i.getName().startsWith("de.jare.jsoncasted.")))
                .findFirst().orElseThrow();
        final String imported = someJceUnit.getImports().stream()
                .filter(i -> !i.isStaticImport() && i.getName().startsWith("de.jare.jsoncasted."))
                .map(ImportDecl::getName).findFirst().orElseThrow();
        assertNotNull(jc.byFqn(imported), "imported jc type resolvable in merged project: " + imported);
        assertSame(jc.resolveType(imported.substring(imported.lastIndexOf('.') + 1), someJceUnit),
                jc.byFqn(imported), "simple name via import resolves to the jc type");

        System.out.println("[lite-src] jc=" + jcFiles + " files/" + jc.totalErrors() + " err, jce=" + jceFiles
                + " files, merged units=" + jc.getUnits().size());
        assertTrue(jc.totalErrors() < jcFiles / 5, "recovery errors stay a small minority: " + jc.totalErrors());
    }

    private static Path findSrc(String dir) {
        for (String base : new String[]{".", "..", "../.."}) {
            final Path d = Path.of(base, dir, "src");
            if (Files.isDirectory(d)) {
                return d;
            }
        }
        return null;
    }

    @Test
    public void jcSourceTreeLoadsCompletely() throws Exception {
        Path src = Path.of("src");
        if (!Files.isDirectory(src)) {
            src = Path.of("../src");
        }
        assertTrue(Files.isDirectory(src), "jc src reachable from working dir");
        final long javaFiles = Files.walk(src).filter(p -> p.toString().endsWith(".java")).count();
        final long t0 = System.nanoTime();
        final LiteProject p = JavaLiteProjectService.loadProject(src, "jsonCasted");
        final long millis = (System.nanoTime() - t0) / 1_000_000;
        assertEquals(p.getUnits().size(), (int) javaFiles, "every .java file became a unit");
        assertTrue(p.byPackage("de.jare.jsoncasted.gen").size() >= 10, "gen package indexed: "
                + p.byPackage("de.jare.jsoncasted.gen").size());
        assertNotNull(p.byFqn("de.jare.jsoncasted.gen.GeneratorSet"));
        System.out.println("[lite] jc src: " + javaFiles + " files, " + p.totalErrors()
                + " recovery errors, " + millis + " ms");
        assertTrue(millis < 20_000, "parses fast enough: " + millis + " ms");
    }
}
