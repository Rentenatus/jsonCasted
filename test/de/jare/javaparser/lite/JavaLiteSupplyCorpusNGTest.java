/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.testng.SkipException;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Corpus guard over the external {@code git_supply} tree (the JME3 supply prototype): every
 * "src..." / "test..." source root under the repo root is loaded as its own project —
 * src, src_earth, src_jme, src_world, test, test_jme.
 * All units must parse WITHOUT recovery errors (the corpus contains empty member declarations
 * {@code void m() { ... };}, enum constants with comments in their args and class bodies) and every
 * unit must roundtrip through print → reparse → print identically. Skipped when the sibling repo is
 * not reachable from the working directory.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteSupplyCorpusNGTest {

    private static Path findSupplyRoot() {
        for (String base : new String[]{"..", "../..", "."}) {
            final Path d = Path.of(base, "git_supply");
            if (Files.isDirectory(d.resolve("src"))) {
                return d;
            }
        }
        final Path abs = Path.of("/d/git_supply");
        return Files.isDirectory(abs.resolve("src")) ? abs : null;
    }

    /** All "src..."/"test..." directories under the supply root, sorted for deterministic output. */
    private static List<Path> sourceRoots(Path root) throws IOException {
        try (Stream<Path> s = Files.list(root)) {
            final List<Path> roots = new ArrayList<>();
            s.filter(Files::isDirectory)
                    .filter(d -> {
                        final String n = d.getFileName().toString();
                        return n.startsWith("src") || n.startsWith("test");
                    })
                    .forEach(roots::add);
            Collections.sort(roots);
            return roots;
        }
    }

    private static List<LiteProject> loadAll() throws IOException {
        final Path root = findSupplyRoot();
        if (root == null) {
            throw new SkipException("sibling repo git_supply not reachable — skip supply corpus test");
        }
        final List<LiteProject> projects = new ArrayList<>();
        for (Path r : sourceRoots(root)) {
            if (Files.walk(r).noneMatch(p -> p.toString().endsWith(".java"))) {
                continue;
            }
            projects.add(JavaLiteProjectService.loadProject(r, r.getFileName().toString()));
        }
        if (projects.isEmpty()) {
            throw new SkipException("no src/test roots with java files under git_supply — skip");
        }
        return projects;
    }

    private static int unitErrorCount(LiteCompilationUnit u) {
        int n = u.getErrors().size();
        for (TypeDecl t : allTypes(u)) {
            n += t.getErrors().size();
        }
        return n;
    }

    private static List<TypeDecl> allTypes(LiteCompilationUnit u) {
        final List<TypeDecl> out = new ArrayList<>(u.getTypes());
        for (TypeDecl t : new ArrayList<>(u.getTypes())) {
            collectNested(t, out);
        }
        return out;
    }

    private static void collectNested(TypeDecl t, List<TypeDecl> out) {
        for (FieldDecl f : t.getFields()) {
            if (f.getAnonymousClass() != null) {
                out.add(f.getAnonymousClass());
                collectNested(f.getAnonymousClass(), out);
            }
        }
        for (TypeDecl n : t.getNestedTypes()) {
            if (!out.contains(n)) {
                out.add(n);
                collectNested(n, out);
            }
        }
    }

    @Test
    public void supplyCorpusParsesWithoutRecoveryErrors() throws Exception {
        final List<LiteProject> projects = loadAll();
        int units = 0;
        int errors = 0;
        long files = 0;
        for (LiteProject p : projects) {
            units += p.getUnits().size();
            errors += p.totalErrors();
            files += Files.walk(Path.of(p.getSourceRoot())).filter(f -> f.toString().endsWith(".java")).count();
        }
        System.out.println("[supply] roots=" + projects.size() + " files=" + files + " units=" + units
                + " recoveryErrors=" + errors);
        assertEquals(units, (int) files, "every .java file became a unit");
        assertTrue(units > 300, "meaningful corpus across all src*/test* roots: " + units);
        assertEquals(errors, 0, "zero recovery errors on the whole supply corpus");
        final LiteProject jme = projects.stream().filter(p -> p.getName().equals("src_jme")).findFirst().orElseThrow();
        assertNotNull(jme.byFqn("de.jare.jme.cam.JaReCamControlXYpp"), "spot-check FQN index in src_jme");
    }

    @Test
    public void supplyUnitsRoundtripThroughPrintAndReparse() throws Exception {
        final List<LiteProject> projects = loadAll();
        int clean = 0;
        int anonFields = 0;
        final List<String> nonIdempotent = new ArrayList<>();
        for (LiteProject p : projects) {
            for (LiteCompilationUnit u : p.getUnits()) {
                if (unitErrorCount(u) != 0) {
                    continue; // corpus must be clean anyway (asserted above) — belt and braces
                }
                clean++;
                final String p1 = JavaLitePrinter.print(u);
                final String p2 = JavaLitePrinter.print(JavaLiteParserService.parse(p1));
                if (!p1.equals(p2)) {
                    nonIdempotent.add(p.getName() + ":" + u.getSourceFile());
                }
                for (TypeDecl t : allTypes(u)) {
                    for (FieldDecl f : t.getFields()) {
                        if (f.getAnonymousClass() != null) {
                            anonFields++;
                        }
                    }
                }
            }
        }
        System.out.println("[supply] cleanUnits=" + clean + " anonClassFields=" + anonFields
                + " nonIdempotent=" + nonIdempotent.size()
                + (nonIdempotent.isEmpty() ? "" : " e.g. " + nonIdempotent.subList(0, Math.min(5, nonIdempotent.size()))));
        assertTrue(anonFields > 0, "real code contains anonymous classes and they parse structured: " + anonFields);
        assertTrue(nonIdempotent.isEmpty(), "printer idempotent on every supply unit: " + nonIdempotent);
    }

    @Test
    public void supplyUsageQueryFindsClassDeclarationsProjectWide() throws Exception {
        final List<LiteProject> projects = loadAll();
        final LiteProject merged = projects.get(0);
        for (int i = 1; i < projects.size(); i++) {
            merged.getUnits().addAll(projects.get(i).getUnits()); // index collision irrelevant for raw search
        }
        final List<LiteUsageQuery.UsageHit> hits = LiteUsageQuery.search(merged, Pattern.compile("\\bclass\\s+\\w+"), null);
        System.out.println("[supply] usage hits=" + hits.size() + " of units=" + merged.getUnits().size());
        assertTrue(hits.size() > merged.getUnits().size() / 2,
                "usage query finds class declarations in most units: " + hits.size());
        for (LiteUsageQuery.UsageHit h : hits) {
            assertTrue(h.line() >= 1 && h.offset() >= 0 && h.matchedText() != null && !h.matchedText().isBlank());
        }
    }
}
