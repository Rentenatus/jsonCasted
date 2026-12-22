/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.javaparser.lite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Tests for the Layer-3 usage query fallback (requirement
 * docs/requirements/2026-12-22-requirement-lite-usage-query-fallback.md): regex over raw texts with
 * comments and string literals masked, optional import filter via LiteProject.resolveType, hits
 * carrying file/line/offset/matchedText of the original source.
 */
public class LiteUsageQueryNGTest {

    private static final String USAGE_A = """
            package demo.a;

            import demo.b.Helper;

            public class UsesHelper {
                // Helper.help() appears in this comment and must NOT match
                public int run() {
                    String s = "Helper.help() in a string must NOT match";
                    return Helper.help(1);
                }
            }
            """;

    private static final String OTHER = """
            package demo.c;

            public class Other {
                public int help() { return 0; } // local method named help, no import of Helper
            }
            """;

    private static LiteProject project() throws Exception {
        final Path root = Files.createTempDirectory("lite-usage");
        Files.createDirectories(root.resolve("demo/a"));
        Files.createDirectories(root.resolve("demo/c"));
        Files.writeString(root.resolve("demo/a/UsesHelper.java"), USAGE_A);
        Files.writeString(root.resolve("demo/c/Other.java"), OTHER);
        Files.createDirectories(root.resolve("demo/b"));
        Files.writeString(root.resolve("demo/b/Helper.java"),
                "package demo.b;\npublic class Helper { public static int help(int x) { return x; } }\n");
        return JavaLiteProjectService.loadProject(root, "usage-test");
    }

    @Test
    public void findsRealUsagesButNotCommentsOrStrings() throws Exception {
        final LiteProject p = project();
        final List<LiteUsageQuery.UsageHit> hits = LiteUsageQuery.search(p, Pattern.compile("Helper\\.help"), null);
        // one real usage in UsesHelper.java, plus the declaration "help" in Helper.java does not match
        // (pattern needs "Helper.help"); the comment and the string literal must be masked out
        assertEquals(hits.size(), 1, "only the real call matches: " + hits);
        final LiteUsageQuery.UsageHit hit = hits.get(0);
        assertEquals(hit.file(), "demo/a/UsesHelper.java");
        assertEquals(hit.matchedText(), "Helper.help");
        assertEquals(hit.line(), 9, "line of the real call in the original source");
        final String src = p.byFile("demo/a/UsesHelper.java").getSourceText();
        assertEquals(src.substring(hit.offset(), hit.offset() + hit.matchedText().length()), "Helper.help",
                "offset points into the original (unmasked) source");
    }

    @Test
    public void importFilterRestrictsToUnitsResolvingTheType() throws Exception {
        final LiteProject p = project();
        // "help" matches in UsesHelper.java (call), Other.java (local method), Helper.java (decl) —
        // with the import filter only units importing/same-packaging Helper survive:
        // UsesHelper.java (import demo.b.Helper) and Helper.java itself (package demo.b)
        final List<LiteUsageQuery.UsageHit> all = LiteUsageQuery.search(p, Pattern.compile("\\bhelp\\b"), null);
        assertTrue(all.size() >= 3, "unfiltered finds call, local method and declaration: " + all.size());
        final List<LiteUsageQuery.UsageHit> filtered = LiteUsageQuery.search(p, Pattern.compile("\\bhelp\\b"), "Helper");
        assertEquals(filtered.size(), 2, "importing unit + declaring unit survive: " + filtered);
        assertTrue(filtered.stream().noneMatch(h -> h.file().equals("demo/c/Other.java")),
                "Other.java does not import Helper and is filtered out: " + filtered);
    }

    @Test
    public void nullAndBlankArgumentsAreSafe() throws Exception {
        final LiteProject p = project();
        assertTrue(LiteUsageQuery.search(null, Pattern.compile("x"), null).isEmpty());
        assertTrue(LiteUsageQuery.search(p, null, null).isEmpty());
        assertFalse(LiteUsageQuery.search(p, Pattern.compile("help"), "  ").isEmpty(),
                "blank filter behaves like no filter");
    }
}
