/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the Layer-1 indentation heuristic (jc docs/concepts/lite-parse-model.md §4,
 * {@link BraceMatcher}): a forgotten {@code }} mid-block is located via line indentation, wrapped
 * header lines still match the stack top, one-liners and {@code } else {}} chains stay clean.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteBraceRecoveryNGTest {

    @Test
    public void wellFormattedFileHasNoBraceMismatches() {
        final String src = """
                class A {
                    void m() {
                        if (x) {
                            a();
                        } else {
                            b();
                        }
                        if (y) { c(); }
                    }
                }
                """;
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        assertTrue(u.getErrors().isEmpty(), "no mismatches: " + errMsgs(u));
        assertTrue(u.getTypes().get(0).getErrors().isEmpty());
        assertEquals(u.getTypes().get(0).getMethods().size(), 1);
    }

    @Test
    public void forgottenCloseBraceMidIfIsReportedAndRecovered() {
        // the '}' at indent 4 was meant to close m(), but the if's '}' is forgotten.
        // Brace matching is pure nesting (token stream is exact): the class block stays unclosed
        // at EOF and the missing '}' is reported there; the method itself still recovers.
        // (The old indent-equal search misfired on wrapped header lines and produced hundreds of
        // phantom errors on real code — see JavaLiteBigRoundtripNGTest.)
        final String src = """
                class A {
                    void m() {
                        if (x) {
                            a();
                            b();
                    }
                }
                """;
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        assertEquals(u.getTypes().size(), 1, "class recovered");
        assertEquals(u.getTypes().get(0).getName(), "A");
        assertEquals(u.getTypes().get(0).getMethods().size(), 1, "method signature still parsed");
        final String all = errMsgs(u);
        assertTrue(all.contains("suspected missing '}'"), "missing-} reported: " + all);
    }

    @Test
    public void wrappedConditionLineStillMatchesStackTop() {
        // the '{' of the if sits on the continuation line (deeper indent); the '}' at if-indent
        // must still close the if (fallback stack top), not an outer block
        final String src = """
                class A {
                    void m() {
                        if (veryLongCondition &&
                                otherCondition) {
                            a();
                        }
                    }
                }
                """;
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        assertTrue(u.getErrors().isEmpty(), "no mismatches despite wrapped header: " + errMsgs(u));
        assertTrue(u.getTypes().get(0).getErrors().isEmpty());
    }

    @Test
    public void extraCloseBraceIsReportedAtItsPosition() {
        final String src = "class A {\n    int x;\n}\n}\n";
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        assertEquals(u.getTypes().size(), 1);
        assertTrue(errMsgs(u).contains("unmatched '}'"), "extra } reported: " + errMsgs(u));
    }

    @Test
    public void tabsAreExpandedForIndentComparison() {
        final String src = "class A {\n\tvoid m() {\n\t\tif (x) {\n\t\t\ta();\n\t\t}\n\t}\n}\n";
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        assertTrue(u.getErrors().isEmpty(), "tab-indented file clean: " + errMsgs(u));
        assertTrue(u.getTypes().get(0).getErrors().isEmpty());
    }

    private static String errMsgs(LiteCompilationUnit u) {
        final StringBuilder sb = new StringBuilder();
        for (ErrorNode e : u.getErrors()) {
            sb.append(e.getMessage()).append(" | ");
        }
        for (TypeDecl t : u.getTypes()) {
            for (ErrorNode e : t.getErrors()) {
                sb.append(e.getMessage()).append(" | ");
            }
        }
        return sb.toString();
    }
}
