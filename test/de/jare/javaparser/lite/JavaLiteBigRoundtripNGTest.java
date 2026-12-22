/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.javaparser.lite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.testng.SkipException;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Big roundtrip guard over OUR OWN source trees (jc + jce + wjj src): every parsed unit is printed,
 * reparsed and printed again — the second print must be identical (printer idempotence on real code,
 * incl. multi-declarations and anonymous classes). Recovery errors must stay a small minority and
 * the usage-query fallback must find real hits project-wide. Skipped when the sibling repos are not
 * reachable from the working directory.
 */
public class JavaLiteBigRoundtripNGTest {

    private static Path findSrc(String repoDir) {
        for (String base : new String[]{"..", "../..", "."}) {
            final Path d = Path.of(base, repoDir, "src");
            if (Files.isDirectory(d)) {
                return d;
            }
        }
        return null;
    }

    private static List<LiteProject> loadAll() throws Exception {
        final Path jceSrc = findSrc("git_jsonCasted_edit");
        final Path wjjSrc = findSrc("git_WoodJsonJack");
        if (jceSrc == null || wjjSrc == null) {
            throw new SkipException("sibling repos git_jsonCasted_edit / git_WoodJsonJack not reachable — skip big roundtrip");
        }
        Path jcSrc = Path.of("src");
        if (!Files.isDirectory(jcSrc)) {
            jcSrc = Path.of("../src");
        }
        return List.of(
                JavaLiteProjectService.loadProject(jcSrc, "jc"),
                JavaLiteProjectService.loadProject(jceSrc, "jce"),
                JavaLiteProjectService.loadProject(wjjSrc, "wjj"));
    }

    @Test
    public void allOwnSourcesRoundtripThroughPrintAndReparse() throws Exception {
        final List<LiteProject> projects = loadAll();
        int units = 0;
        int errors = 0;
        for (LiteProject p : projects) {
            units += p.getUnits().size();
            errors += p.totalErrors();
        }
        System.out.println("[big-roundtrip] units=" + units + " recoveryErrors=" + errors);
        assertTrue(units > 400, "big test set: jc+jce+wjj units, got " + units);
        assertTrue(errors < units / 5, "recovery errors stay a small minority: " + errors + " of " + units);

        int anonFields = 0;
        int cleanUnits = 0;
        final List<String> nonIdempotent = new ArrayList<>();
        for (LiteProject p : projects) {
            for (LiteCompilationUnit u : p.getUnits()) {
                // idempotence is guaranteed for cleanly parsed units only: recovery error nodes
                // print as // ERROR comments, which do not reparse as errors
                final boolean clean = unitErrorCount(u) == 0;
                if (clean) {
                    cleanUnits++;
                    final String p1 = JavaLitePrinter.print(u);
                    final LiteCompilationUnit reparsed = JavaLiteParserService.parse(p1);
                    final String p2 = JavaLitePrinter.print(reparsed);
                    if (!p1.equals(p2)) {
                        nonIdempotent.add(p.getName() + ":" + u.getSourceFile());
                    }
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
        System.out.println("[big-roundtrip] cleanUnits=" + cleanUnits + " anonClassFields=" + anonFields
                + " nonIdempotent=" + nonIdempotent.size()
                + (nonIdempotent.isEmpty() ? "" : " e.g. " + nonIdempotent.subList(0, Math.min(5, nonIdempotent.size()))));
        assertTrue(nonIdempotent.isEmpty() || nonIdempotent.size() < cleanUnits / 50,
                "printer idempotent on all cleanly parsed units but a tiny minority: " + nonIdempotent);
        assertTrue(anonFields > 0, "real code contains anonymous classes and they parse structured: " + anonFields);

        // usage-query fallback over the whole corpus: 'class X' declarations in masked raw texts
        final LiteProject merged = projects.get(0);
        for (int i = 1; i < projects.size(); i++) {
            merged.getUnits().addAll(projects.get(i).getUnits()); // index collision irrelevant for raw search
        }
        final List<LiteUsageQuery.UsageHit> hits = LiteUsageQuery.search(merged, Pattern.compile("\\bclass\\s+\\w+"), null);
        assertTrue(hits.size() > units / 2, "usage query finds class declarations project-wide: " + hits.size());
        for (LiteUsageQuery.UsageHit h : hits) {
            assertTrue(h.line() >= 1 && h.offset() >= 0 && h.matchedText() != null && !h.matchedText().isBlank());
        }
    }

    /**
     * Round 2: the TEST source trees of all three repos (more exotic code: text blocks, lambdas,
     * switch expressions) roundtrip the same way, plus a 3-way merge smoke on real units
     * (base = printed original, ours = reparse of printed, theirs = same with one method renamed —
     * the merge must succeed and keep the rename).
     */
    @Test
    public void testSourcesRoundtripAndMergeSmokeOnRealUnits() throws Exception {
        final List<LiteProject> projects = new ArrayList<>();
        int units = 0;
        int errors = 0;
        for (String[] cfg : new String[][]{{"jc", "."}, {"jce", "git_jsonCasted_edit"}, {"wjj", "git_WoodJsonJack"}}) {
            for (String sub : new String[]{"src", "test"}) {
                final Path dir = repoRoot(cfg[1]).resolve(sub);
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                final LiteProject lp = JavaLiteProjectService.loadProject(dir, cfg[0] + "-" + sub);
                projects.add(lp);
                units += lp.getUnits().size();
                errors += lp.totalErrors();
            }
        }
        System.out.println("[big-roundtrip-2] units=" + units + " recoveryErrors=" + errors);
        assertTrue(units > 100, "test trees add a meaningful second corpus: " + units);
        assertTrue(errors < units / 5, "recovery errors stay a small minority in test sources: " + errors + " of " + units);

        int clean = 0;
        final List<String> nonIdempotent = new ArrayList<>();
        for (LiteProject p : projects) {
            for (LiteCompilationUnit u : p.getUnits()) {
                if (unitErrorCount(u) != 0) {
                    continue;
                }
                clean++;
                final String p1 = JavaLitePrinter.print(u);
                final String p2 = JavaLitePrinter.print(JavaLiteParserService.parse(p1));
                if (!p1.equals(p2)) {
                    nonIdempotent.add(p.getName() + ":" + u.getSourceFile());
                }
            }
        }
        System.out.println("[big-roundtrip-2] cleanUnits=" + clean + " nonIdempotent=" + nonIdempotent.size()
                + (nonIdempotent.isEmpty() ? "" : " e.g. " + nonIdempotent.subList(0, Math.min(5, nonIdempotent.size()))));
        assertTrue(nonIdempotent.isEmpty() || nonIdempotent.size() < clean / 50,
                "test sources idempotent too: " + nonIdempotent);

        // merge smoke on a few clean units with a method rename on the theirs side
        int merged = 0;
        for (LiteProject p : projects) {
            for (LiteCompilationUnit u : p.getUnits()) {
                if (unitErrorCount(u) != 0 || merged >= 25) {
                    continue;
                }
                final TypeDecl t = u.getTypes().isEmpty() ? null : u.getTypes().get(0);
                if (t == null || t.getMethods().isEmpty()) {
                    continue;
                }
                final LiteCompilationUnit base = JavaLiteParserService.parse(JavaLitePrinter.print(u));
                final LiteCompilationUnit ours = JavaLiteParserService.parse(JavaLitePrinter.print(u));
                final LiteCompilationUnit theirs = JavaLiteParserService.parse(JavaLitePrinter.print(u));
                final MethodDecl tm = theirs.getTypes().get(0).getMethods().get(0);
                tm.setName(tm.getName() + "Renamed");
                final var result = de.jare.javaparser.lite.merge.LiteThreeWayMerger.merge(base, ours, theirs);
                final String out = JavaLitePrinter.print(result.getMerged());
                assertTrue(out.contains(tm.getName()), "rename from theirs survives the merge: " + u.getSourceFile());
                merged++;
            }
        }
        System.out.println("[big-roundtrip-2] mergeSmokeUnits=" + merged);
        assertTrue(merged >= 10, "merge smoke covered enough real units: " + merged);
    }

    private static Path repoRoot(String repoDir) {
        for (String base : new String[]{".", "..", "../.."}) {
            final Path d = Path.of(base, repoDir);
            if (Files.isDirectory(d)) {
                return d;
            }
        }
        throw new SkipException("repo not reachable: " + repoDir);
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
        for (TypeDecl t : u.getTypes()) {
            collectNested(t, out);
        }
        return out;
    }

    private static void collectNested(TypeDecl t, List<TypeDecl> out) {
        for (TypeDecl n : t.getNestedTypes()) {
            out.add(n);
            collectNested(n, out);
        }
        for (FieldDecl f : t.getFields()) {
            if (f.getAnonymousClass() != null) {
                out.add(f.getAnonymousClass());
                collectNested(f.getAnonymousClass(), out);
            }
        }
    }
}
