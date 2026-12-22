/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.JavaLiteParserService;
import de.jare.javaparser.lite.JavaLitePrinter;
import de.jare.javaparser.lite.LiteCompilationUnit;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the deterministic three-way lite merge (wjj generator-as-model.md §6.2, jc
 * generation-levels.md §4): gen-added members are inserted, gen-removed untouched members are really
 * deleted, gen-changed + user-untouched takes gen, both-changed conflicts keep the user version and
 * are reported; base == null is additive-only.
 *
 * @author Janusch Rentenatus
 */
public class LiteThreeWayMergerNGTest {

    private static LiteCompilationUnit parse(String src) {
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        assertFalse(LiteNorm.hasErrors(u), "test input must parse clean");
        return u;
    }

    private static String print(LiteCompilationUnit u) {
        return JavaLitePrinter.print(u);
    }

    @Test
    public void genAddedMemberIsInsertedUserMembersSurvive() {
        final String base = """
                public class Calc {
                    public int basis() {
                        return 1;
                    }
                }
                """;
        final String ours = """
                public class Calc {
                    public int basis() {
                        return 1;
                    }
                    public int premium() {
                        return 2;
                    }
                }
                """;
        final String theirs = """
                public class Calc {
                    public int basis() {
                        return 1;
                    }
                    // user comment
                    public int userLogic() {
                        return 42;
                    }
                }
                """;
        final MergeResult r = LiteThreeWayMerger.merge(parse(base), parse(ours), parse(theirs));
        assertFalse(r.hasConflicts(), "no conflicts expected: " + r.getConflicts());
        final String out = print(r.getMerged());
        assertTrue(out.contains("premium()"), "gen-added member inserted: " + out);
        assertTrue(out.contains("userLogic()"), "user member kept: " + out);
        assertTrue(out.contains("// user comment"), "user comment kept: " + out);
        assertFalse(LiteNorm.hasErrors(parse(out)), "merged output parses clean");
    }

    @Test
    public void genRemovedUntouchedMemberIsReallyDeleted() {
        final String base = """
                public class Calc {
                    public int old() {
                        return 0;
                    }
                    public int keep() {
                        return 1;
                    }
                }
                """;
        final String ours = """
                public class Calc {
                    public int keep() {
                        return 1;
                    }
                }
                """;
        final String theirs = base; // user did not touch the file
        final MergeResult r = LiteThreeWayMerger.merge(parse(base), parse(ours), parse(theirs));
        assertFalse(r.hasConflicts());
        final String out = print(r.getMerged());
        assertFalse(out.contains("old()"), "gen-removed untouched member is deleted: " + out);
        assertTrue(out.contains("keep()"));
    }

    @Test
    public void genRemovedButUserChangedMemberConflictsAndKeepsUser() {
        final String base = """
                public class Calc {
                    public int old() {
                        return 0;
                    }
                }
                """;
        final String ours = """
                public class Calc {
                }
                """;
        final String theirs = """
                public class Calc {
                    public int old() {
                        return 99; // user fixed it
                    }
                }
                """;
        final MergeResult r = LiteThreeWayMerger.merge(parse(base), parse(ours), parse(theirs));
        assertTrue(r.hasConflicts(), "conflict reported");
        assertEquals(r.getConflicts().get(0).getRule(), MergeConflict.Rule.REMOVED_BY_GEN_USER_CHANGED);
        assertEquals(r.getConflicts().get(0).getResolution(), MergeConflict.Resolution.KEEP_USER);
        final String out = print(r.getMerged());
        assertTrue(out.contains("return 99"), "user's changed member kept: " + out);
    }

    @Test
    public void genChangedSignatureWithUserUntouchedTakesGen() {
        final String base = """
                public class Calc {
                    public int calc(int x) {
                        return x;
                    }
                }
                """;
        final String ours = """
                public class Calc {
                    public long calc(int x, int y) {
                        return x + y;
                    }
                }
                """;
        final String theirs = base; // untouched
        final MergeResult r = LiteThreeWayMerger.merge(parse(base), parse(ours), parse(theirs));
        assertFalse(r.hasConflicts());
        final String out = print(r.getMerged());
        assertTrue(out.contains("long calc(int x, int y)"), "gen signature taken: " + out);
    }

    @Test
    public void bothChangedBodyConflictsAndKeepsUser() {
        final String base = """
                public class Calc {
                    public int calc() {
                        return 1;
                    }
                }
                """;
        final String ours = """
                public class Calc {
                    public int calc() {
                        return 2;
                    }
                }
                """;
        final String theirs = """
                public class Calc {
                    public int calc() {
                        return 3; // user logic
                    }
                }
                """;
        final MergeResult r = LiteThreeWayMerger.merge(parse(base), parse(ours), parse(theirs));
        assertTrue(r.hasConflicts());
        assertEquals(r.getConflicts().get(0).getRule(), MergeConflict.Rule.BOTH_CHANGED);
        final String out = print(r.getMerged());
        assertTrue(out.contains("return 3"), "keep user on conflict (phase 1): " + out);
    }

    @Test
    public void withoutBaseMergeIsAdditiveOnly() {
        final String ours = """
                public enum Kind {
                    BASIS,
                    KOMFORT
                }
                """;
        final String theirs = """
                public enum Kind {
                    BASIS,
                    PREMIUM
                }
                """;
        final MergeResult r = LiteThreeWayMerger.merge(null, parse(ours), parse(theirs));
        assertTrue(r.isAdditiveOnly());
        final String out = print(r.getMerged());
        assertTrue(out.contains("PREMIUM"), "user-added constant kept: " + out);
        assertTrue(out.contains("KOMFORT"), "gen-added constant inserted: " + out);
        assertTrue(out.contains("BASIS"));
        // additive-only: nothing was removed — PREMIUM (only in theirs) survives even though gen "removed" it
        assertFalse(r.hasConflicts());
    }

    @Test
    public void importsAreUnionOfUserAndGen() {
        final String base = """
                import java.util.List;
                public class Calc {
                }
                """;
        final String ours = """
                import java.util.List;
                import java.util.Map;
                public class Calc {
                }
                """;
        final String theirs = """
                import java.util.List;
                import java.util.ArrayList;
                public class Calc {
                }
                """;
        final MergeResult r = LiteThreeWayMerger.merge(parse(base), parse(ours), parse(theirs));
        final String out = print(r.getMerged());
        assertTrue(out.contains("import java.util.ArrayList;"), "user import kept: " + out);
        assertTrue(out.contains("import java.util.Map;"), "gen import added: " + out);
    }
}
