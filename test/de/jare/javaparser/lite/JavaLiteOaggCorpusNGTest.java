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
import java.util.List;
import java.util.regex.Pattern;
import org.testng.SkipException;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Corpus guard over the external {@code git_oagg/src} tree (the AGG graph-grammar editor, ~383 old-style
 * Java files: C-style array declarators {@code int array[]}, generic constructor calls
 * {@code new HashMap<String, Integer>()}, comments inside array initializers, {@code >>} in nested
 * generics). Every unit must parse WITHOUT recovery errors and every unit must roundtrip through
 * print → reparse → print identically. Skipped when the sibling repo is not reachable from the
 * working directory.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteOaggCorpusNGTest {

    private static Path findOaggSrc() {
        for (String base : new String[]{"..", "../..", "."}) {
            final Path d = Path.of(base, "git_oagg", "src");
            if (Files.isDirectory(d)) {
                return d;
            }
        }
        final Path abs = Path.of("/d/git_oagg/src");
        return Files.isDirectory(abs) ? abs : null;
    }

    private static LiteProject loadOagg() throws IOException {
        final Path src = findOaggSrc();
        if (src == null) {
            throw new SkipException("sibling repo git_oagg not reachable — skip oagg corpus test");
        }
        return JavaLiteProjectService.loadProject(src, "oagg");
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
    public void oaggCorpusParsesWithoutRecoveryErrors() throws Exception {
        final LiteProject p = loadOagg();
        final long javaFiles = Files.walk(Path.of(p.getSourceRoot())).filter(f -> f.toString().endsWith(".java")).count();
        System.out.println("[oagg] files=" + javaFiles + " units=" + p.getUnits().size() + " recoveryErrors=" + p.totalErrors());
        assertEquals(p.getUnits().size(), (int) javaFiles, "every .java file became a unit");
        assertTrue(p.getUnits().size() > 300, "meaningful corpus: " + p.getUnits().size());
        assertEquals(p.totalErrors(), 0, "zero recovery errors on the whole oagg corpus");
        assertNotNull(p.byFqn("agg.xt_basis.GraGra"), "spot-check FQN index");
        final LiteCompilationUnit gra = p.byFqn("agg.xt_basis.GraGra") == null ? null : p.byFile("agg/xt_basis/GraGra.java");
        assertNotNull(gra);
        assertNotNull(p.resolveType("GraGra", gra), "simple-name resolution inside the same package");
    }

    @Test
    public void oaggUnitsRoundtripThroughPrintAndReparse() throws Exception {
        final LiteProject p = loadOagg();
        int clean = 0;
        final List<String> nonIdempotent = new ArrayList<>();
        for (LiteCompilationUnit u : p.getUnits()) {
            if (unitErrorCount(u) != 0) {
                continue; // corpus must be clean anyway (asserted above) — belt and braces
            }
            clean++;
            final String p1 = JavaLitePrinter.print(u);
            final String p2 = JavaLitePrinter.print(JavaLiteParserService.parse(p1));
            if (!p1.equals(p2)) {
                nonIdempotent.add(u.getSourceFile());
            }
        }
        System.out.println("[oagg] cleanUnits=" + clean + " nonIdempotent=" + nonIdempotent.size()
                + (nonIdempotent.isEmpty() ? "" : " e.g. " + nonIdempotent.subList(0, Math.min(5, nonIdempotent.size()))));
        assertEquals(clean, p.getUnits().size(), "all units clean");
        assertTrue(nonIdempotent.isEmpty(), "printer idempotent on every oagg unit: " + nonIdempotent);
    }

    @Test
    public void oaggUsageQueryFindsClassDeclarationsProjectWide() throws Exception {
        final LiteProject p = loadOagg();
        final List<LiteUsageQuery.UsageHit> hits = LiteUsageQuery.search(p, Pattern.compile("\\bclass\\s+\\w+"), null);
        System.out.println("[oagg] usage hits=" + hits.size() + " of units=" + p.getUnits().size());
        assertTrue(hits.size() > p.getUnits().size() / 2,
                "usage query finds class declarations in most units: " + hits.size());
        for (LiteUsageQuery.UsageHit h : hits) {
            assertTrue(h.line() >= 1 && h.offset() >= 0 && h.matchedText() != null && !h.matchedText().isBlank());
        }
    }
}
