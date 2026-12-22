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
 * Tests of the deterministic lite printer (jc docs/concepts/lite-parse-model.md §4):
 * parse→print→parse→print is idempotent, comments/bodies survive, ERROR nodes print as markers,
 * and a real jc source file parses cleanly.
 *
 * @author Janusch Rentenatus
 */
public class JavaLitePrinterNGTest {

    private static final String SAMPLE = """
            package de.jare.demo;

            import java.util.List;

            // demo class
            public class Demo {
                private int count = 42;

                public int getCount() {
                    return count;
                }
            }
            """;

    @Test
    public void printIsDeterministicAndIdempotent() {
        final LiteCompilationUnit u1 = JavaLiteParserService.parse(SAMPLE);
        assertTrue(u1.getErrors().isEmpty(), "clean: " + u1.getErrors());
        final String p1 = JavaLitePrinter.print(u1);
        assertTrue(p1.contains("package de.jare.demo;"));
        assertTrue(p1.contains("import java.util.List;"));
        assertTrue(p1.contains("// demo class"));
        assertTrue(p1.contains("public class Demo {"));
        assertTrue(p1.contains("private int count = 42;"));
        assertTrue(p1.contains("public int getCount() {"));
        assertTrue(p1.contains("return count;"), "opaque body printed verbatim");

        final LiteCompilationUnit u2 = JavaLiteParserService.parse(p1);
        assertTrue(u2.getErrors().isEmpty(), "reparse of printed output clean: " + u2.getErrors());
        final String p2 = JavaLitePrinter.print(u2);
        assertEquals(p2, p1, "print∘parse is idempotent");
        assertEquals(u2.getTypes().get(0).getMethods().get(0).getBodyRaw().trim(),
                u1.getTypes().get(0).getMethods().get(0).getBodyRaw().trim(), "body survives the roundtrip");
    }

    @Test
    public void brokenModelStillPrintsWithErrorMarkers() {
        final String broken = "class A { void m( { int x; ";
        final LiteCompilationUnit u = JavaLiteParserService.parse(broken);
        final String printed = JavaLitePrinter.print(u);
        assertTrue(printed.contains("class A {"), "partial structure printed");
        assertTrue(printed.contains("// ERROR @"), "error marker printed: " + printed);
    }

    /**
     * Regression (bug 2026-12-22-lite-printer-detaches-trailing-comment-on-member-insert, rewisp N131):
     * a trailing line comment on a member's line must stay on that line (byte-exact incl. the gap)
     * when another member is inserted after it — not move to its own line below the inserted member.
     */
    @Test
    public void trailingCommentStaysOnItsLineWhenMemberIsInserted() {
        final String src = """
                public class A {
                    private int value = 1;
                    private String label = "a";   // trailing comment
                    // own-line comment before close
                }
                """;
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        final TypeDecl t = u.getTypes().get(0);
        assertTrue(u.getErrors().isEmpty() && t.getErrors().isEmpty());
        final FieldDecl label = t.getFields().get(1);
        assertEquals(label.getTrailingComment(), "   // trailing comment", "raw slice incl. gap stored");
        assertEquals(t.getClosingComments(), java.util.List.of("// own-line comment before close"));

        // print1 keeps the comment on label's line
        final String p1 = JavaLitePrinter.print(u);
        assertTrue(p1.contains("private String label = \"a\";   // trailing comment" + '\n'), "print1: " + p1);

        // rewisp-style addField: append a field, print again — the comment must NOT move below it
        final FieldDecl count = new FieldDecl();
        count.setModifiers(java.util.List.of("private"));
        count.setType("int");
        count.setName("count");
        count.setInitializerRaw("0");
        t.getFields().add(count);
        final String p2 = JavaLitePrinter.print(u);
        assertTrue(p2.contains("private String label = \"a\";   // trailing comment" + '\n' + "    private int count = 0;"),
                "comment stays on label's line, count inserted after: " + p2);

        // roundtrip stays idempotent
        final String p3 = JavaLitePrinter.print(JavaLiteParserService.parse(p2));
        assertEquals(p3, p2, "idempotent after insert");
    }

    @Test
    public void realJcSourceFileParsesCleanlyAndRoundtrips() throws Exception {
        Path f = Path.of("src/de/jare/jsoncasted/gen/GeneratorSet.java");
        if (!Files.exists(f)) {
            f = Path.of("../src/de/jare/jsoncasted/gen/GeneratorSet.java");
        }
        assertTrue(Files.exists(f), "jc repo root reachable from the working directory");
        final String src = Files.readString(f);
        final LiteCompilationUnit u = JavaLiteParserService.parse(src);
        assertTrue(u.getErrors().isEmpty(), "real file parses clean: "
                + u.getErrors().stream().map(e -> e.getOffset() + ":" + e.getMessage()).toList());
        assertEquals(u.getTypes().size(), 1);
        final TypeDecl t = u.getTypes().get(0);
        assertEquals(t.getName(), "GeneratorSet");
        assertTrue(t.getMethods().size() >= 4, "methods found: " + t.getMethods().size());
        assertTrue(t.getFields().size() >= 2, "fields found: " + t.getFields().size());

        final String p1 = JavaLitePrinter.print(u);
        final LiteCompilationUnit u2 = JavaLiteParserService.parse(p1);
        assertTrue(u2.getErrors().isEmpty(), "reparse clean");
        assertEquals(JavaLitePrinter.print(u2), p1, "idempotent on a real file");
        assertEquals(u2.getTypes().get(0).getMethods().size(), t.getMethods().size(), "same method count after roundtrip");
    }
}
