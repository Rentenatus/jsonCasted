/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic printer of the Java Lite model (concept: jc docs/concepts/lite-parse-model.md §4):
 * the model is the truth — original formatting is normalized (fixed indent), comments print above
 * their declaration, opaque blobs ({@code bodyRaw}, {@code initializerRaw}) print verbatim.
 * Parse→print→parse→print is idempotent. ERROR nodes print as a marker comment plus their raw text,
 * so even a broken model prints back to (approximately) the original source.
 *
 * @author Janusch Rentenatus
 */
public final class JavaLitePrinter {

    private static final String INDENT = "    ";

    private JavaLitePrinter() {
    }

    public static String print(LiteCompilationUnit unit) {
        final StringBuilder sb = new StringBuilder();
        if (unit.getPackageName() != null && !unit.getPackageName().isBlank()) {
            sb.append("package ").append(unit.getPackageName()).append(";\n\n");
        }
        for (ImportDecl imp : unit.getImports()) {
            sb.append("import ");
            if (imp.isStaticImport()) {
                sb.append("static ");
            }
            sb.append(imp.getName()).append(";\n");
        }
        if (!unit.getImports().isEmpty()) {
            sb.append('\n');
        }
        for (TypeDecl t : unit.getTypes()) {
            printType(sb, t, 0);
            sb.append('\n');
        }
        for (ErrorNode e : unit.getErrors()) {
            printError(sb, e, 0);
        }
        for (String c : unit.getClosingComments()) {
            sb.append(c).append('\n');
        }
        return sb.toString();
    }

    /** Appends the raw trailing-comment slice (incl. the gap) of a member/type, if present. */
    private static void appendTrailing(StringBuilder sb, String trailingComment) {
        if (trailingComment != null && !trailingComment.isEmpty()) {
            sb.append(trailingComment);
        }
    }

    private static void printType(StringBuilder sb, TypeDecl t, int depth) {
        final String ind = INDENT.repeat(depth);
        for (String c : t.getLeadingComments()) {
            sb.append(ind).append(c).append('\n');
        }
        for (String a : t.getAnnotations()) {
            sb.append(ind).append(a).append('\n');
        }
        sb.append(ind);
        for (String m : t.getModifiers()) {
            sb.append(m).append(' ');
        }
        sb.append(t.getKind().getLiteral()).append(' ').append(t.getName());
        if (t.getTypeParameters() != null) {
            sb.append(t.getTypeParameters());
        }
        if (t.getHeaderParamsRaw() != null) {
            sb.append(t.getHeaderParamsRaw());
        }
        if (t.getExtendsName() != null) {
            sb.append(" extends ").append(t.getExtendsName());
        }
        if (!t.getImplementsNames().isEmpty()) {
            sb.append(" implements ").append(String.join(", ", t.getImplementsNames()));
        }
        sb.append(" {\n");
        if (t.getKind() == TypeKind.ENUM) {
            // enum constants (fields with type == null) print as a comma-separated list
            // terminated by ';' — printing them as `NAME = (...);` fields would not reparse
            // (the enum-constant syntax expects NAME followed by ',', ';', '(' or '}')
            final List<FieldDecl> constants = new ArrayList<>();
            final List<FieldDecl> rest = new ArrayList<>();
            for (FieldDecl f : t.getFields()) {
                (f.getType() == null ? constants : rest).add(f);
            }
            for (int i = 0; i < constants.size(); i++) {
                final FieldDecl c = constants.get(i);
                for (String cm : c.getLeadingComments()) {
                    sb.append(INDENT.repeat(depth + 1)).append(cm).append('\n');
                }
                sb.append(INDENT.repeat(depth + 1)).append(c.getName());
                if (c.getInitializerRaw() != null) {
                    sb.append(c.getInitializerRaw()); // includes the parens: NAME(args)
                }
                if (c.getAnonymousClass() != null) {
                    sb.append(" {\n");
                    printAnonymousMembers(sb, c.getAnonymousClass(), depth + 1);
                    sb.append(INDENT.repeat(depth + 1)).append('}');
                }
                sb.append(i < constants.size() - 1 ? "," : ";");
                appendTrailing(sb, c.getTrailingComment());
                sb.append('\n');
            }
            for (FieldDecl f : rest) {
                printField(sb, f, depth + 1);
            }
        } else {
            for (FieldDecl f : t.getFields()) {
                printField(sb, f, depth + 1);
            }
        }
        for (MethodDecl m : t.getMethods()) {
            if ("<clinit>".equals(m.getName())) {
                continue; // static initializer from bytecode — no signature value, not printable as source
            }
            printMethod(sb, m, depth + 1);
        }
        for (TypeDecl n : t.getNestedTypes()) {
            printType(sb, n, depth + 1);
        }
        for (ErrorNode e : t.getErrors()) {
            printError(sb, e, depth + 1);
        }
        for (String c : t.getClosingComments()) {
            sb.append(INDENT.repeat(depth + 1)).append(c).append('\n');
        }
        sb.append(ind).append('}');
        appendTrailing(sb, t.getTrailingComment());
        sb.append('\n');
    }

    private static void printMethod(StringBuilder sb, MethodDecl m, int depth) {
        final String ind = INDENT.repeat(depth);
        for (String c : m.getLeadingComments()) {
            sb.append(ind).append(c).append('\n');
        }
        for (String a : m.getAnnotations()) {
            sb.append(ind).append(a).append(' ');
        }
        sb.append(ind);
        for (String mod : m.getModifiers()) {
            sb.append(mod).append(' ');
        }
        if (m.getTypeParameters() != null) {
            sb.append(m.getTypeParameters()).append(' ');
        }
        if (!m.isConstructor() && m.getReturnType() != null) {
            sb.append(m.getReturnType()).append(' ');
        }
        sb.append(m.getName()).append('(');
        sb.append(joinParams(m.getParams()));
        sb.append(')');
        if (!m.getThrowsNames().isEmpty()) {
            sb.append(" throws ").append(String.join(", ", m.getThrowsNames()));
        }
        if (m.getBodyStart() >= 0) {
            // bodyRaw is verbatim (parser preserves the original inner text incl. indentation) —
            // re-indenting here would grow the text on every print∘parse roundtrip
            sb.append(" {").append(m.getBodyRaw() == null ? "" : m.getBodyRaw())
                    .append('}');
            appendTrailing(sb, m.getTrailingComment());
            sb.append('\n');
        } else if (m.getBodyRaw() != null) {
            sb.append(" default ").append(m.getBodyRaw()).append(';');
            appendTrailing(sb, m.getTrailingComment());
            sb.append('\n');
        } else {
            sb.append(';');
            appendTrailing(sb, m.getTrailingComment());
            sb.append('\n');
        }
    }

    private static String joinParams(List<ParamDecl> params) {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < params.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            final ParamDecl p = params.get(i);
            for (String a : p.getAnnotations()) {
                sb.append(a).append(' ');
            }
            if (p.isFinalModifier()) {
                sb.append("final ");
            }
            sb.append(p.getType() == null ? "" : p.getType()).append(' ').append(p.getName());
        }
        return sb.toString();
    }

    private static void printField(StringBuilder sb, FieldDecl f, int depth) {
        final String ind = INDENT.repeat(depth);
        for (String c : f.getLeadingComments()) {
            sb.append(ind).append(c).append('\n');
        }
        // initializer blocks: <static-init> / <init> print as bare blocks
        if (f.getName() != null && f.getName().startsWith("<")) {
            sb.append(ind);
            if ("<static-init>".equals(f.getName())) {
                sb.append("static ");
            }
            sb.append("{").append(f.getInitializerRaw() == null ? "" : f.getInitializerRaw());
            sb.append('}');
            appendTrailing(sb, f.getTrailingComment());
            sb.append('\n');
            return;
        }
        for (String a : f.getAnnotations()) {
            sb.append(ind).append(a).append(' ');
        }
        sb.append(ind);
        for (String m : f.getModifiers()) {
            sb.append(m).append(' ');
        }
        if (f.getType() != null) {
            sb.append(f.getType()).append(' ');
        }
        sb.append(f.getName());
        if (f.getAnonymousClass() != null) {
            printAnonymousInitializer(sb, f.getAnonymousClass(), depth);
        } else if (f.getType() == null && f.getInitializerRaw() != null) {
            // enum constant with arguments: initializerRaw already includes the parens
            sb.append(f.getInitializerRaw());
        } else if (f.getInitializerRaw() != null) {
            sb.append(" = ").append(f.getInitializerRaw());
        }
        sb.append(';');
        appendTrailing(sb, f.getTrailingComment());
        sb.append('\n');
    }

    /** Prints the members of an anonymous class body (fields, methods, nested types, errors). */
    private static void printAnonymousMembers(StringBuilder sb, TypeDecl anon, int depth) {
        for (FieldDecl f : anon.getFields()) {
            printField(sb, f, depth + 1);
        }
        for (MethodDecl m : anon.getMethods()) {
            printMethod(sb, m, depth + 1);
        }
        for (TypeDecl n : anon.getNestedTypes()) {
            printType(sb, n, depth + 1);
        }
        for (ErrorNode e : anon.getErrors()) {
            printError(sb, e, depth + 1);
        }
    }

    /**
     * Prints a {@code new X(args) { ...members... }} initializer from its structured TypeDecl
     * (kind ANONYMOUS), so signature edits inside the anonymous class are reflected in the print.
     */
    private static void printAnonymousInitializer(StringBuilder sb, TypeDecl anon, int depth) {
        final String ind = INDENT.repeat(depth);
        sb.append(" = new ").append(anon.getExtendsName() == null ? "?" : anon.getExtendsName());
        sb.append('(').append(anon.getHeaderParamsRaw() == null ? "" : anon.getHeaderParamsRaw()).append(')');
        sb.append(" {\n");
        printAnonymousMembers(sb, anon, depth);
        sb.append(ind).append('}');
    }

    private static void printError(StringBuilder sb, ErrorNode e, int depth) {
        final String ind = INDENT.repeat(depth);
        sb.append(ind).append("// ERROR @").append(e.getOffset()).append(": ")
                .append(e.getMessage() == null ? "" : e.getMessage().replace('\n', ' ')).append('\n');
        if (e.getRawText() != null && !e.getRawText().isBlank()) {
            sb.append(ind).append("// raw: ").append(e.getRawText().replace('\n', ' ')).append('\n');
        }
    }

}
