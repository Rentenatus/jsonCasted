/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.javaparser.lite;

import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Tests for anonymous classes as their own TypeDecl (requirement
 * docs/requirements/2026-12-22-requirement-anonymous-class-typedecl.md): a field initializer
 * {@code new X(args) { ... }} parses into FieldDecl.anonymousClass (kind ANONYMOUS, extendsName=X,
 * headerParamsRaw=args) with structurally parsed members; plain {@code new X()} stays a raw
 * initializer; the printer reconstructs the anonymous class from the structure and is idempotent.
 * Anonymous classes inside method bodies stay opaque (bodyRaw) — by design.
 */
public class JavaLiteAnonClassNGTest {

    private static final String SRC = """
            package demo;

            public class C {
                Runnable r = new Runnable() {
                    public void run() { System.out.println("x"); }
                    private int state = 0;
                };
                Foo f = new Foo(1, "a") { void m() {} };
                Bar b = new Bar();
                Runnable x = new java.util.ArrayList<>() { }, y;
            }
            """;

    @Test
    public void anonymousClassParsesAsOwnTypeDecl() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse(SRC);
        assertTrue(unit.getErrors().isEmpty(), "clean parse: " + unit.getErrors());
        final TypeDecl c = unit.getTypes().get(0);
        assertTrue(c.getErrors().isEmpty(), "no member errors: " + c.getErrors());
        assertEquals(c.getFields().size(), 5, "r, f, b, x, y (multi-declaration split)");

        final FieldDecl r = c.getFields().get(0);
        final TypeDecl anon = r.getAnonymousClass();
        assertNotNull(anon, "anonymous class parsed");
        assertEquals(anon.getKind(), TypeKind.ANONYMOUS);
        assertEquals(anon.getExtendsName(), "Runnable");
        assertEquals(anon.getName(), "Runnable");
        assertEquals(anon.getHeaderParamsRaw(), "");
        assertEquals(anon.getMethods().size(), 1);
        assertEquals(anon.getMethods().get(0).getName(), "run");
        assertTrue(anon.getMethods().get(0).getBodyRaw().contains("println"));
        assertEquals(anon.getFields().size(), 1);
        assertEquals(anon.getFields().get(0).getName(), "state");
        assertNotNull(r.getInitializerRaw(), "raw 'new ... { ... }' text kept for reference");
        assertTrue(r.getInitializerRaw().contains("new Runnable()"));
    }

    @Test
    public void ctorArgsAndGenericsAreKept() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse(SRC);
        final TypeDecl c = unit.getTypes().get(0);
        final FieldDecl f = c.getFields().get(1);
        assertEquals(f.getAnonymousClass().getExtendsName(), "Foo");
        assertEquals(f.getAnonymousClass().getHeaderParamsRaw(), "1, \"a\"");
        assertEquals(f.getAnonymousClass().getMethods().size(), 1);

        final FieldDecl x = c.getFields().get(3);
        assertEquals(x.getAnonymousClass().getExtendsName(), "java.util.ArrayList<>");
        assertEquals(x.getAnonymousClass().getName(), "ArrayList");
    }

    @Test
    public void plainNewWithoutBodyStaysRawInitializer() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse(SRC);
        final FieldDecl b = unit.getTypes().get(0).getFields().get(2);
        assertNull(b.getAnonymousClass());
        assertEquals(b.getInitializerRaw(), "new Bar()");
        // second declarator of the multi-declaration has no initializer at all
        assertNull(unit.getTypes().get(0).getFields().get(4).getInitializerRaw());
    }

    @Test
    public void printReconstructsAnonymousClassAndIsIdempotent() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse(SRC);
        final String p1 = JavaLitePrinter.print(unit);
        assertTrue(p1.contains("new Runnable() {"), "printer reconstructs the anonymous class");
        final LiteCompilationUnit reparsed = JavaLiteParserService.parse(p1);
        assertTrue(reparsed.getErrors().isEmpty());
        assertNotNull(reparsed.getTypes().get(0).getFields().get(0).getAnonymousClass(),
                "reparse keeps the anonymous class structured");
        assertEquals(JavaLitePrinter.print(reparsed), p1, "print is idempotent");
    }

    @Test
    public void liteCopyDeepCopiesAnonymousClass() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse(SRC);
        final FieldDecl r = unit.getTypes().get(0).getFields().get(0);
        final FieldDecl copy = LiteCopy.field(r);
        assertNotNull(copy.getAnonymousClass());
        copy.getAnonymousClass().getMethods().get(0).setName("renamed");
        assertEquals(r.getAnonymousClass().getMethods().get(0).getName(), "run",
                "original anonymous class untouched by the copy");
    }

    /**
     * Regression (whitebox review A2): one broken member inside an anonymous class body must not
     * discard the whole structured anon class — the member becomes an ErrorNode on the anon type
     * and the remaining members still parse.
     */
    @Test
    public void anonClassWithOneBrokenMemberKeepsStructure() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse("""
                class C {
                    Runnable r = new Runnable() {
                        public void run() { }
                        void broken( { }
                        int good = 3;
                    };
                    int after = 4;
                }
                """);
        final TypeDecl c = unit.getTypes().get(0);
        assertTrue(c.getErrors().isEmpty(), "class itself clean: " + c.getErrors());
        assertEquals(c.getFields().stream().map(FieldDecl::getName).toList(), java.util.List.of("r", "after"));
        final TypeDecl anon = c.getFields().get(0).getAnonymousClass();
        assertNotNull(anon, "anon class still parsed structurally");
        assertEquals(anon.getMethods().stream().map(MethodDecl::getName).toList(), java.util.List.of("run"));
        assertEquals(anon.getErrors().size(), 1, "broken member recorded as error on the anon type");
        assertEquals(anon.getFields().stream().map(FieldDecl::getName).toList(), java.util.List.of("good"),
                "member after the broken one survived inside the anon body");
    }

    @Test
    public void anonymousClassInMethodBodyStaysOpaque() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse("""
                class C {
                    void m() { Runnable r = new Runnable() { public void run() {} }; }
                }
                """);
        final MethodDecl m = unit.getTypes().get(0).getMethods().get(0);
        assertTrue(m.getBodyRaw().contains("new Runnable()"),
                "method bodies stay opaque bodyRaw by design");
    }
}
