/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the Java Lite parser (jc docs/concepts/lite-parse-model.md §4): Layer-1 literal/comment
 * masking + brace matching, Layer-2 signature scanning, comment attachment, ERROR recovery into
 * partial models.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteParserNGTest {

    @Test
    public void parsesClassWithFieldAndMethodSignatures() {
        final String src = """
                package de.jare.demo;

                import java.util.List;
                import static java.util.Objects.requireNonNull;

                // demo class
                @Deprecated
                public class Demo extends Base implements Serializable {
                    private int count = 42;

                    public int getCount() {
                        return count;
                    }

                    public <T> T echo(T input) throws IllegalStateException {
                        return input;
                    }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "clean parse: " + unit.getErrors());
        assertEquals(unit.getPackageName(), "de.jare.demo");
        assertEquals(unit.getImports().size(), 2);
        assertEquals(unit.getImports().get(0).getName(), "java.util.List");
        assertTrue(unit.getImports().get(1).isStaticImport());
        assertEquals(unit.getImports().get(1).getName(), "java.util.Objects.requireNonNull");

        assertEquals(unit.getTypes().size(), 1);
        final TypeDecl t = unit.getTypes().get(0);
        assertEquals(t.getKind(), TypeKind.CLASS);
        assertEquals(t.getName(), "Demo");
        assertEquals(t.getModifiers(), List.of("public"));
        assertEquals(t.getAnnotations(), List.of("@Deprecated"));
        assertEquals(t.getLeadingComments(), List.of("// demo class"));
        assertEquals(t.getExtendsName(), "Base");
        assertEquals(t.getImplementsNames(), List.of("Serializable"));
        assertTrue(t.getBodyStart() > 0 && t.getBodyEnd() > t.getBodyStart(), "brace extent recorded");

        assertEquals(t.getFields().size(), 1);
        final FieldDecl f = t.getFields().get(0);
        assertEquals(f.getType(), "int");
        assertEquals(f.getName(), "count");
        assertEquals(f.getInitializerRaw(), "42");

        assertEquals(t.getMethods().size(), 2);
        final MethodDecl m0 = t.getMethods().get(0);
        assertEquals(m0.getReturnType(), "int");
        assertEquals(m0.getName(), "getCount");
        assertTrue(m0.getParams().isEmpty());
        assertEquals(m0.getBodyRaw().trim(), "return count;");
        assertTrue(m0.getBodyStart() > 0 && m0.getBodyEnd() > m0.getBodyStart(), "method brace extent");
        final MethodDecl m1 = t.getMethods().get(1);
        assertEquals(m1.getTypeParameters(), "<T>");
        assertEquals(m1.getReturnType(), "T");
        assertEquals(m1.getParams().get(0).getType(), "T");
        assertEquals(m1.getParams().get(0).getName(), "input");
        assertEquals(m1.getThrowsNames(), List.of("IllegalStateException"));
    }

    @Test
    public void bracesInsideStringsCharsAndTextBlocksDoNotBreakLayer1() {
        final String src = """
                class Tricky {
                    String s = "}{{";
                    char c = '}';
                    String tb = \"\"\"
                        { "nested": [1,2] }
                        \"\"\";
                    void m() {
                        if (s.isEmpty()) { System.out.println("{"); }
                    }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "clean parse despite literal braces: " + unit.getErrors());
        final TypeDecl t = unit.getTypes().get(0);
        assertEquals(t.getFields().size(), 3);
        assertEquals(t.getMethods().size(), 1);
        assertEquals(t.getMethods().get(0).getBodyRaw().trim(), "if (s.isEmpty()) { System.out.println(\"{\"); }");
        assertTrue(t.getBodyEnd() > t.getBodyStart() && t.getBodyEnd() <= src.length(), "type body ends at the last closing brace");
    }

    @Test
    public void parsesInterfaceWithAbstractAndDefaultMethodsAndNestedType() {
        final String src = """
                interface Shape {
                    double area();
                    default String describe() { return "shape"; }
                    class Helper { int x; }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "clean: " + unit.getErrors());
        final TypeDecl t = unit.getTypes().get(0);
        assertEquals(t.getKind(), TypeKind.INTERFACE);
        assertEquals(t.getMethods().size(), 2);
        assertNull(t.getMethods().get(0).getBodyRaw(), "abstract method has no body");
        assertEquals(t.getMethods().get(1).getBodyRaw().trim(), "return \"shape\";");
        assertEquals(t.getNestedTypes().size(), 1);
        assertEquals(t.getNestedTypes().get(0).getName(), "Helper");
    }

    @Test
    public void parsesEnumConstantsAndRecordHeader() {
        final String src = """
                enum Color { RED, GREEN, BLUE }
                record Point(int x, int y) { }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "clean: " + unit.getErrors());
        final TypeDecl en = unit.getTypes().get(0);
        assertEquals(en.getKind(), TypeKind.ENUM);
        assertEquals(en.getFields().size(), 3);
        assertNull(en.getFields().get(0).getType(), "enum constant has no type");
        assertEquals(en.getFields().get(0).getName(), "RED");
        final TypeDecl rec = unit.getTypes().get(1);
        assertEquals(rec.getKind(), TypeKind.RECORD);
        assertEquals(rec.getHeaderParamsRaw(), "(int x, int y)");
    }

    @Test
    public void annotationArgumentsWithParensAreCapturedRaw() {
        final String src = """
                @SuppressWarnings({"unchecked", "raw"})
                @Anno(x = 1, y = foo(2))
                class A { }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "clean: " + unit.getErrors());
        assertEquals(unit.getTypes().get(0).getAnnotations(),
                List.of("@SuppressWarnings({\"unchecked\", \"raw\"})", "@Anno(x = 1, y = foo(2))"));
    }

    @Test
    public void brokenSourceRecoversIntoErrorNodesWithPartialModel() {
        final String src = """
                package p;
                class Good {
                    int a;
                    void m( { // broken parameter list
                    int b;
                }
                }
                class AlsoGood { int c; }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertEquals(unit.getPackageName(), "p");
        assertEquals(unit.getTypes().size(), 2, "both types recovered: " + unit.getErrors());
        final TypeDecl good = unit.getTypes().get(0);
        assertEquals(good.getName(), "Good");
        assertFalse(good.getErrors().isEmpty(), "broken member became an ErrorNode in the type");
        final ErrorNode err = good.getErrors().get(0);
        assertTrue(err.getMessage() != null && !err.getMessage().isBlank());
        assertTrue(err.getRawText() != null && err.getRawText().contains("{"), "raw text of the defective section: "
                + err.getRawText());
        assertEquals(good.getFields().stream().filter(f -> "a".equals(f.getName())).count(), 1L,
                "member before the broken one parsed");
        assertTrue(err.getRawText().contains("int b"), "the defective section incl. the swallowed member is in the raw text");
        assertEquals(unit.getTypes().get(1).getName(), "AlsoGood");
    }

    @Test
    public void unclosedBraceYieldsErrorNodeNotException() {
        final String src = "class A { void m() { int x; ";
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        // parser must not throw; the partial type is kept and the unclosed braces surface as error nodes
        assertEquals(unit.getTypes().size(), 1, "partial type kept: " + unit.getErrors());
        assertEquals(unit.getTypes().get(0).getName(), "A");
        assertFalse(unit.getTypes().get(0).getErrors().isEmpty(), "unclosed brace recovered as error node on the type");
    }

    /**
     * Multi declarations in one field statement (int x, y;) parse as one FieldDecl per declarator,
     * sharing type/modifiers — regression: the whole statement became an ERROR node before.
     */
    @Test
    public void multiDeclarationFieldsParseAsSeparateDecls() {
        final String src = """
                class C {
                    int x, y;
                    private static final String A = "a", B = "b", C;
                    int[] arr = {1, 2}, other;
                    Runnable r = () -> run(1, 2), s;
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "clean parse: " + unit.getErrors());
        final TypeDecl t = unit.getTypes().get(0);
        assertTrue(t.getErrors().isEmpty(), "no member error nodes: " + t.getErrors());
        // x, y, A, B, C, arr, other, r, s
        assertEquals(t.getFields().size(), 9);

        assertEquals(t.getFields().get(0).getName(), "x");
        assertEquals(t.getFields().get(0).getType(), "int");
        assertEquals(t.getFields().get(1).getName(), "y");
        assertEquals(t.getFields().get(1).getType(), "int");
        assertNull(t.getFields().get(1).getInitializerRaw());

        // initializer must stop at the top-level ',' — regression: ", B = \"b\", C" was swallowed
        // into A's initializer and B/C vanished silently
        final FieldDecl a = t.getFields().get(2);
        assertEquals(a.getName(), "A");
        assertEquals(a.getInitializerRaw(), "\"a\"");
        assertEquals(a.getModifiers(), List.of("private", "static", "final"));
        assertEquals(t.getFields().get(3).getName(), "B");
        assertEquals(t.getFields().get(3).getInitializerRaw(), "\"b\"");
        assertEquals(t.getFields().get(4).getName(), "C");
        assertNull(t.getFields().get(4).getInitializerRaw());

        // commas inside array initializers / lambda bodies must not split the declarator
        assertEquals(t.getFields().get(5).getName(), "arr");
        assertEquals(t.getFields().get(5).getType(), "int[]");
        assertEquals(t.getFields().get(5).getInitializerRaw(), "{1, 2}");
        assertEquals(t.getFields().get(6).getName(), "other");
        assertEquals(t.getFields().get(7).getName(), "r");
        assertEquals(t.getFields().get(7).getInitializerRaw(), "() -> run(1, 2)");
        assertEquals(t.getFields().get(8).getName(), "s");
    }

    /**
     * The same multi-declarator statement must survive the print roundtrip as valid Java
     * (the printer normalizes to one declarator per line — deterministic printer, model is truth).
     */
    /**
     * Real-code constructs found by the big roundtrip (JavaLiteBigRoundtripNGTest): generic
     * implements/extends/throws clauses, annotations before nested type keywords, non-sealed,
     * and compact record constructors all parse without recovery errors.
     */
    @Test
    public void realWorldHeaderConstructsParseClean() {
        final String src = """
                package demo;

                public non-sealed class C implements java.util.Iterator<java.lang.String> {
                    @FunctionalInterface
                    public interface S { void w() throws java.io.IOException; }

                    record P(int x) {
                        public P {
                            if (x < 0) throw new IllegalArgumentException();
                        }
                    }

                    @Override
                    public boolean hasNext() { return false; }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "clean parse: " + unit.getErrors());
        final TypeDecl c = unit.getTypes().get(0);
        assertTrue(c.getErrors().isEmpty(), "no member errors: " + c.getErrors());
        assertEquals(c.getModifiers(), List.of("public", "non-sealed"));
        assertEquals(c.getImplementsNames(), List.of("java.util.Iterator<java.lang.String>"));
        assertEquals(c.getNestedTypes().size(), 2, "interface S + record P");
        final TypeDecl p = c.getNestedTypes().get(1);
        assertEquals(p.getKind(), TypeKind.RECORD);
        assertEquals(p.getMethods().size(), 1, "compact constructor parsed");
        assertTrue(p.getMethods().get(0).isConstructor());
        assertTrue(p.getMethods().get(0).getBodyRaw().contains("IllegalArgumentException"));
    }

    /**
     * Regression (whitebox review A1): a stray ')' inside a defective member must not push the
     * skipToSync depth counter below zero — otherwise the terminating ';' no longer sits at depth 0
     * and the sync would swallow every following member up to the enclosing '}'.
     */
    @Test
    public void strayCloserDoesNotOverSkipPastSemicolon() {
        // trailing comma in the param list throws at the ')' — skipToSync then meets the stray
        // ')' first. Before the clamp fix the depth counter went negative, the terminating ';' no
        // longer sat at depth 0, and the sync swallowed every following member up to a '}'.
        final String src = """
                class A {
                    void m(int x, ) ;
                    int good = 2;
                    void n() { }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        final TypeDecl a = unit.getTypes().get(0);
        assertEquals(a.getName(), "A");
        assertEquals(a.getErrors().size(), 1, "broken member became one error node: " + a.getErrors());
        assertEquals(a.getFields().stream().filter(f -> "good".equals(f.getName())).count(), 1L,
                "member after the ';' survived the sync");
        assertEquals(a.getMethods().stream().map(MethodDecl::getName).toList(), List.of("n"),
                "method after the broken member survived");
    }

    /**
     * Regression (whitebox review A1, initializer lane): a stray ')' inside a field initializer
     * must not push readInitializerAtDepthZero's depth below zero — otherwise the terminating ';'
     * is never seen and the scanner runs to EOF, swallowing all following members.
     */
    @Test
    public void strayCloserInInitializerDoesNotSwallowFollowingMembers() {
        final String src = """
                class A {
                    int broken = f(1));
                    int good = 2;
                    void m() { }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        final TypeDecl a = unit.getTypes().get(0);
        assertEquals(a.getName(), "A");
        assertEquals(a.getFields().stream().map(FieldDecl::getName).toList(), List.of("broken", "good"),
                "both fields parsed — the stray ')' stayed inside the raw initializer");
        assertEquals(a.getFields().get(0).getInitializerRaw(), "f(1))");
        assertEquals(a.getMethods().stream().map(MethodDecl::getName).toList(), List.of("m"));
    }

    /**
     * Regression (oagg corpus): the ',' inside generic constructor arguments
     * {@code new HashMap<String, Integer>()} must not split a multi-declaration — the initializer
     * scanner tracks angle depth (a '&lt;' counts only when a matching '&gt;' followed by '(' is
     * ahead, so comparisons like {@code a < b} still split normally).
     */
    @Test
    public void genericConstructorArgsDoNotSplitMultiDeclaration() {
        final String src = """
                import java.util.HashMap;
                import java.util.Map;
                class F {
                    final HashMap<String, Integer> m = new HashMap<String, Integer>(), n = new HashMap<>();
                    final Map<String, java.util.HashSet<Object>> deep = new HashMap<String, java.util.HashSet<Object>>();
                    int x = a < b, y = 2 > 1 ? 3 : 4;
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        final TypeDecl f = unit.getTypes().get(0);
        assertTrue(f.getErrors().isEmpty(), "no errors: " + f.getErrors());
        assertEquals(f.getFields().stream().map(FieldDecl::getName).toList(), List.of("m", "n", "deep", "x", "y"));
        assertEquals(f.getFields().get(0).getType(), "HashMap<String, Integer>");
        assertEquals(f.getFields().get(0).getInitializerRaw(), "new HashMap<String, Integer>()");
        assertEquals(f.getFields().get(2).getType(), "Map<String, java.util.HashSet<Object>>");
        assertEquals(f.getFields().get(3).getInitializerRaw(), "a < b", "comparison is not mistaken for generics");
        assertEquals(f.getFields().get(4).getInitializerRaw(), "2 > 1 ? 3 : 4");
    }

    /**
     * Regression (oagg corpus): C-style array declarators {@code int array[]} / {@code Class<?> p[]}
     * parse as Java-style array types {@code int[]} / {@code Class<?>[]} (fields and params), and the
     * normalized form roundtrips through print + reparse.
     */
    @Test
    public void cStyleArrayDeclaratorsNormalizeToJavaStyle() {
        final String src = """
                class F {
                    int array[];
                    static protected String msgTexts[] = new String[20];
                    public IntArray(int array[]) { }
                    static Method getMethod(Class<?> clazz, Class<?> paramTypes[]) { return null; }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        final TypeDecl f = unit.getTypes().get(0);
        assertTrue(f.getErrors().isEmpty(), "no errors: " + f.getErrors());
        assertEquals(f.getFields().get(0).getType(), "int[]");
        assertEquals(f.getFields().get(0).getName(), "array");
        assertEquals(f.getFields().get(1).getType(), "String[]");
        assertEquals(f.getMethods().get(0).getParams().get(0).getType(), "int[]");
        assertEquals(f.getMethods().get(1).getParams().get(1).getType(), "Class<?>[]");
        final String printed = JavaLitePrinter.print(unit);
        assertTrue(printed.contains("int[] array;"), "normalized print: " + printed);
        final LiteCompilationUnit reparsed = JavaLiteParserService.parse(printed);
        assertTrue(reparsed.getErrors().isEmpty(), "reparse clean: " + reparsed.getErrors());
        assertTrue(JavaLitePrinter.print(reparsed).equals(printed), "print idempotent after normalization");
    }

    /**
     * Regression (oagg corpus, AvailableHandlers): comments inside a field initializer stay in the
     * raw initializer only and must not re-attach as leading comments of the next member — otherwise
     * print → reparse → print is not idempotent.
     */
    @Test
    public void commentsInsideInitializerDoNotDuplicateOnReparse() {
        final String src = """
                class F {
                    protected static String nameList[] = {"a", // first comment
                // second comment
                };
                    /** javadoc of m */
                    void m() { }
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        final TypeDecl f = unit.getTypes().get(0);
        assertTrue(f.getErrors().isEmpty(), "no errors: " + f.getErrors());
        assertEquals(f.getFields().get(0).getType(), "String[]");
        assertTrue(f.getFields().get(0).getInitializerRaw().contains("// first comment"));
        assertEquals(f.getMethods().get(0).getLeadingComments().size(), 1,
                "only the javadoc attaches to m, not the initializer comments: "
                        + f.getMethods().get(0).getLeadingComments());
        final String p1 = JavaLitePrinter.print(unit);
        final String p2 = JavaLitePrinter.print(JavaLiteParserService.parse(p1));
        assertEquals(p2, p1, "print idempotent despite comments inside the initializer");
    }

    /**
     * Regression (supply corpus, OrthoCam___bak___): an empty member declaration — a stray ';'
     * after a method body ({@code void m() { ... };}) — is legal Java (JLS) and must be skipped at
     * member level and between top-level types, not become an ERROR node.
     */
    @Test
    public void emptyMemberDeclarationsAreSkipped() {
        final String src = """
                class A {
                    void m() { };
                    ;
                    int x;
                }
                ;
                class B { }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "no errors: " + unit.getErrors());
        assertEquals(unit.getTypes().stream().map(TypeDecl::getName).toList(), List.of("A", "B"));
        final TypeDecl a = unit.getTypes().get(0);
        assertTrue(a.getErrors().isEmpty(), "no member errors: " + a.getErrors());
        assertEquals(a.getMethods().stream().map(MethodDecl::getName).toList(), List.of("m"));
        assertEquals(a.getFields().stream().map(FieldDecl::getName).toList(), List.of("x"));
    }

    /**
     * Regression (supply corpus, TerrainCalcStepBarsTemplate): a comment inside enum-constant args
     * ({@code Z(/* deep *&#47;) { ... }}) or anonymous-class args stays in the raw args only and must not
     * re-attach as leading comment of the first body member — otherwise print → reparse → print drifts.
     */
    @Test
    public void commentsInsideConstantOrAnonArgsDoNotDuplicateOnReparse() {
        final String src = """
                enum E {
                    X(/* wide */) {
                        @Override public String toString() { return "x"; }
                    },
                    Z(/* deep */) {
                        public boolean isX() { return false; }
                    };
                }
                class C {
                    Runnable r = new Runnable(/* why */) {
                        public void run() { }
                    };
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        assertTrue(unit.getErrors().isEmpty(), "no unit errors: " + unit.getErrors());
        final TypeDecl e = unit.getTypes().get(0);
        assertTrue(e.getErrors().isEmpty(), "no enum errors: " + e.getErrors());
        final String p1 = JavaLitePrinter.print(unit);
        final String p2 = JavaLitePrinter.print(JavaLiteParserService.parse(p1));
        assertEquals(p2, p1, "print idempotent despite comments inside constant/anon args");
        final TypeDecl c = unit.getTypes().get(1);
        final TypeDecl anon = c.getFields().get(0).getAnonymousClass();
        assertNotNull(anon);
        assertEquals(anon.getHeaderParamsRaw(), "/* why */");
        assertTrue(anon.getMethods().get(0).getLeadingComments().isEmpty(),
                "the args comment must not attach to the first anon member: "
                        + anon.getMethods().get(0).getLeadingComments());
    }

    /**
     * Regression (whitebox refactor 2026-12-22): readUntilSemicolonAtDepthZero (annotation default
     * values) shares the clamped-closer semantics with the other depth-zero scanners — a stray ')'
     * in a default value must not swallow the following members.
     */
    @Test
    public void strayCloserInAnnotationDefaultDoesNotSwallowFollowingMembers() {
        final String src = """
                @interface A {
                    int x() default f(1));
                    int y();
                }
                """;
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        final TypeDecl a = unit.getTypes().get(0);
        assertTrue(a.getErrors().isEmpty(), "no errors: " + a.getErrors());
        assertEquals(a.getMethods().stream().map(MethodDecl::getName).toList(), List.of("x", "y"));
        assertEquals(a.getMethods().get(0).getBodyRaw(), "f(1))");
    }

    @Test
    public void multiDeclarationFieldsSurvivePrintRoundtrip() {
        final String src = "class C { int x, y; String s = \"a\", t; }";
        final LiteCompilationUnit unit = JavaLiteParserService.parse(src);
        final String printed = JavaLitePrinter.print(unit);
        final LiteCompilationUnit reparsed = JavaLiteParserService.parse(printed);
        assertTrue(reparsed.getErrors().isEmpty(), "reparse clean: " + reparsed.getErrors());
        final TypeDecl t = reparsed.getTypes().get(0);
        assertTrue(t.getErrors().isEmpty(), "reparse member errors: " + t.getErrors());
        assertEquals(t.getFields().size(), 4);
        assertEquals(t.getFields().get(2).getName(), "s");
        assertEquals(t.getFields().get(2).getInitializerRaw(), "\"a\"");
        assertEquals(t.getFields().get(3).getName(), "t");
    }
}
