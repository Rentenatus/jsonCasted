/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.JavaLiteParserService;
import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.jsoncasted.diff.DeltaOp;
import de.jare.jsoncasted.diff.DeltaType;
import de.jare.jsoncasted.diff.DiffReport;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the {@code DifferableNode} adapter over lite trees (jc lite-parse-model.md §9, wjj
 * generator-as-model.md §6.2 diff view): {@link LiteDiffTrees#diff} runs the jc {@code TreeDiffer} on two
 * Java classes — member matching by signature key, bodies whitespace-insensitive.
 *
 * @author Janusch Rentenatus
 */
public class LiteDiffAdapterNGTest {

    private static LiteCompilationUnit parse(String src) {
        return JavaLiteParserService.parse(src);
    }

    private static boolean hasOp(DiffReport report, DeltaType type, String keyPart) {
        for (DeltaOp op : report.getOps()) {
            if (op.getType() == type && op.getKey() != null && op.getKey().contains(keyPart)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void identicalUnitsProduceEmptyDiff() {
        final String src = """
                package de.jare.demo;
                public class Calc {
                    public int basis() {
                        return 1;
                    }
                }
                """;
        assertTrue(LiteDiffTrees.diff(parse(src), parse(src)).isEmpty());
    }

    @Test
    public void addedRemovedModifiedMembersAppearAsDiffOps() {
        final String a = """
                public class Calc {
                    public int basis() {
                        return 1;
                    }
                    public void old() {
                    }
                }
                """;
        final String b = """
                public class Calc {
                    public int basis() {
                        return 2;
                    }
                    public void added() {
                    }
                }
                """;
        final DiffReport report = LiteDiffTrees.diff(parse(a), parse(b));
        assertTrue(hasOp(report, DeltaType.ADD, "added"), "added method: " + report);
        assertTrue(hasOp(report, DeltaType.REMOVE, "old"), "removed method: " + report);
        assertTrue(hasOp(report, DeltaType.MODIFY, "basis"), "modified method: " + report);
    }

    @Test
    public void whitespaceOnlyBodyChangeIsNoDiff() {
        final String a = """
                public class Calc {
                    public int calc(int x) {
                        return x
                            + 1;
                    }
                }
                """;
        final String b = """
                public class Calc {
                    public int calc(int x) {
                        return x + 1;
                    }
                }
                """;
        assertTrue(LiteDiffTrees.diff(parse(a), parse(b)).isEmpty(),
                "whitespace-only body change is invisible through the adapter");
    }

    @Test
    public void threeWayPlanIsAvailableThroughAdapter() {
        final String base = """
                public class Calc {
                    public int basis() {
                        return 1;
                    }
                }
                """;
        final String ours = base;
        final String theirs = """
                public class Calc {
                    public int basis() {
                        return 1;
                    }
                    public int userCalc() {
                        return 42;
                    }
                }
                """;
        assertNotNull(LiteDiffTrees.threeWay(parse(base), parse(ours), parse(theirs)));
    }
}
