/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.FieldDecl;
import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.javaparser.lite.MethodDecl;
import de.jare.javaparser.lite.ParamDecl;
import de.jare.javaparser.lite.TypeDecl;

import java.util.List;

/**
 * Normalization + member keys for the structural lite diff/merge (concept: jc
 * {@code docs/concepts/lite-parse-model.md} §10, wjj {@code docs/concepts/generator-as-model.md} §6.2).
 * Signatures are compared as whitespace-stripped strings; bodies ({@code bodyRaw}/{@code initializerRaw})
 * are opaque but brace-balanced (guaranteed by the parser), so a whitespace-insensitive comparison is a
 * safe equality test.
 *
 * @author Janusch Rentenatus
 */
public final class LiteNorm {

    private LiteNorm() {
    }

    /** Removes ALL whitespace — blob equality modulo spaces/tabs/newlines. */
    public static String normWs(String s) {
        if (s == null) {
            return "";
        }
        final StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String join(List<String> parts) {
        return parts == null ? "" : String.join(" ", parts);
    }

    /** Member key: identity for matching across base/ours/theirs. */
    public static String methodKey(MethodDecl m) {
        final StringBuilder sb = new StringBuilder("M:");
        sb.append(m.isConstructor() ? "<init>" : m.getName()).append('(');
        if (m.getParams() != null) {
            for (ParamDecl p : m.getParams()) {
                if (p == null) {
                    continue;
                }
                sb.append(normWs(p.getType())).append(p.isVarargs() ? "..." : "").append(',');
            }
        }
        return sb.append(')').toString();
    }

    public static String fieldKey(FieldDecl f) {
        return "F:" + f.getName();
    }

    public static String typeKey(TypeDecl t) {
        return "T:" + t.getKind() + ":" + t.getName();
    }

    /** Normalized signature (everything except the body). */
    public static String methodSig(MethodDecl m) {
        return normWs(join(m.getModifiers())) + '|' + normWs(join(m.getAnnotations())) + '|'
                + normWs(m.getTypeParameters()) + '|' + normWs(m.getReturnType()) + '|'
                + (m.isConstructor() ? "<init>" : m.getName()) + '|'
                + normWs(paramsSig(m.getParams())) + '|' + normWs(join(m.getThrowsNames()));
    }

    private static String paramsSig(List<ParamDecl> params) {
        if (params == null) {
            return "";
        }
        final StringBuilder sb = new StringBuilder();
        for (ParamDecl p : params) {
            if (p == null) {
                continue;
            }
            sb.append(normWs(p.getType())).append(p.isVarargs() ? "..." : "").append(',');
        }
        return sb.toString();
    }

    public static String methodBody(MethodDecl m) {
        return normWs(m.getBodyRaw());
    }

    public static String fieldSig(FieldDecl f) {
        return normWs(join(f.getModifiers())) + '|' + normWs(join(f.getAnnotations())) + '|'
                + normWs(f.getType()) + '|' + f.getName();
    }

    public static String fieldInit(FieldDecl f) {
        return normWs(f.getInitializerRaw());
    }

    public static String typeSig(TypeDecl t) {
        return t.getKind() + "|" + normWs(join(t.getModifiers())) + '|' + normWs(join(t.getAnnotations())) + '|'
                + normWs(t.getTypeParameters()) + '|' + normWs(t.getHeaderParamsRaw()) + '|'
                + normWs(t.getExtendsName()) + '|' + normWs(join(t.getImplementsNames()));
    }

    /** true when the unit or any nested type carries parse ErrorNodes ("unparseable" for the merge). */
    public static boolean hasErrors(LiteCompilationUnit unit) {
        if (unit == null) {
            return false;
        }
        if (unit.getErrors() != null && !unit.getErrors().isEmpty()) {
            return true;
        }
        return unit.getTypes() != null && unit.getTypes().stream().anyMatch(LiteNorm::typeHasErrors);
    }

    private static boolean typeHasErrors(TypeDecl t) {
        if (t == null) {
            return false;
        }
        if (t.getErrors() != null && !t.getErrors().isEmpty()) {
            return true;
        }
        final boolean nested = t.getNestedTypes() != null && t.getNestedTypes().stream().anyMatch(LiteNorm::typeHasErrors);
        return nested;
    }
}
