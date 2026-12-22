/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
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
 * Corpus guard over the external {@code git_java-mcp-server_original/src} tree (Maven layout with
 * main + test, ~45 units): every unit must parse WITHOUT recovery errors and roundtrip through
 * print → reparse → print identically. Skipped when the sibling repo is not reachable from the
 * working directory.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteMcpServerCorpusNGTest {

    private static Path findSrc() {
        for (String base : new String[]{"..", "../..", "."}) {
            final Path d = Path.of(base, "git_java-mcp-server_original", "src");
            if (Files.isDirectory(d)) {
                return d;
            }
        }
        return null; // sibling repo not checked out here — callers skip
    }

    private static LiteProject load() throws Exception {
        final Path src = findSrc();
        if (src == null) {
            throw new SkipException("sibling repo git_java-mcp-server_original not reachable — skip corpus test");
        }
        return JavaLiteProjectService.loadProject(src, "mcp-server-original");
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
    public void mcpServerCorpusParsesWithoutRecoveryErrors() throws Exception {
        final LiteProject p = load();
        final long files = Files.walk(Path.of(p.getSourceRoot())).filter(f -> f.toString().endsWith(".java")).count();
        System.out.println("[mcp] files=" + files + " units=" + p.getUnits().size() + " recoveryErrors=" + p.totalErrors());
        assertEquals(p.getUnits().size(), (int) files, "every .java file (main+test) became a unit");
        assertTrue(p.getUnits().size() > 30, "meaningful corpus: " + p.getUnits().size());
        assertEquals(p.totalErrors(), 0, "zero recovery errors on the whole corpus");
        assertNotNull(p.byFqn("com.softtek.mcp.JavaMcpServer"), "spot-check FQN index");
        final LiteCompilationUnit main = p.byFile("main/java/com/softtek/mcp/JavaMcpServer.java");
        assertNotNull(main, "spot-check file index");
        assertNotNull(p.resolveType("JavaMcpServer", main), "simple-name resolution in same package");
    }

    @Test
    public void mcpServerUnitsRoundtripThroughPrintAndReparse() throws Exception {
        final LiteProject p = load();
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
        System.out.println("[mcp] cleanUnits=" + clean + " nonIdempotent=" + nonIdempotent.size()
                + (nonIdempotent.isEmpty() ? "" : " e.g. " + nonIdempotent.subList(0, Math.min(5, nonIdempotent.size()))));
        assertEquals(clean, p.getUnits().size(), "all units clean");
        assertTrue(nonIdempotent.isEmpty(), "printer idempotent on every unit: " + nonIdempotent);
    }

    @Test
    public void mcpServerUsageQueryFindsClassDeclarationsProjectWide() throws Exception {
        final LiteProject p = load();
        final List<LiteUsageQuery.UsageHit> hits = LiteUsageQuery.search(p, Pattern.compile("\\bclass\\s+\\w+"), null);
        System.out.println("[mcp] usage hits=" + hits.size() + " of units=" + p.getUnits().size());
        assertTrue(hits.size() > p.getUnits().size() / 2,
                "usage query finds class declarations in most units: " + hits.size());
        for (LiteUsageQuery.UsageHit h : hits) {
            assertTrue(h.line() >= 1 && h.offset() >= 0 && h.matchedText() != null && !h.matchedText().isBlank());
        }
    }
}
