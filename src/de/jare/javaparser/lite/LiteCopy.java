/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.util.ArrayList;
import java.util.List;

/**
 * Deep copy for the lite parse POJOs (used by {@link LiteUndoHistory} for member snapshots). The POJOs
 * are plain data with string/list fields — a manual copier keeps this dependency-free and exact.
 */
public final class LiteCopy {

    private LiteCopy() {
    }

    public static LiteCompilationUnit unit(LiteCompilationUnit u) {
        if (u == null) {
            return null;
        }
        final LiteCompilationUnit c = new LiteCompilationUnit();
        c.setPackageName(u.getPackageName());
        c.setSourceFile(u.getSourceFile());
        c.setSourceText(u.getSourceText());
        c.setStartOffset(u.getStartOffset());
        c.setEndOffset(u.getEndOffset());
        for (ImportDecl i : u.getImports()) {
            c.getImports().add(importDecl(i));
        }
        for (TypeDecl t : u.getTypes()) {
            c.getTypes().add(type(t));
        }
        for (ErrorNode e : u.getErrors()) {
            c.getErrors().add(error(e));
        }
        return c;
    }

    public static TypeDecl type(TypeDecl t) {
        if (t == null) {
            return null;
        }
        final TypeDecl c = new TypeDecl();
        c.setKind(t.getKind());
        c.setName(t.getName());
        c.setModifiers(copyStrings(t.getModifiers()));
        c.setAnnotations(copyStrings(t.getAnnotations()));
        c.setTypeParameters(t.getTypeParameters());
        c.setHeaderParamsRaw(t.getHeaderParamsRaw());
        c.setExtendsName(t.getExtendsName());
        c.setImplementsNames(copyStrings(t.getImplementsNames()));
        c.setLeadingComments(copyStrings(t.getLeadingComments()));
        for (MethodDecl m : t.getMethods()) {
            c.getMethods().add(method(m));
        }
        for (FieldDecl f : t.getFields()) {
            c.getFields().add(field(f));
        }
        for (TypeDecl n : t.getNestedTypes()) {
            c.getNestedTypes().add(type(n));
        }
        for (ErrorNode e : t.getErrors()) {
            c.getErrors().add(error(e));
        }
        c.setStartOffset(t.getStartOffset());
        c.setBodyStart(t.getBodyStart());
        c.setBodyEnd(t.getBodyEnd());
        return c;
    }

    public static MethodDecl method(MethodDecl m) {
        if (m == null) {
            return null;
        }
        final MethodDecl c = new MethodDecl();
        c.setConstructor(m.isConstructor());
        c.setModifiers(copyStrings(m.getModifiers()));
        c.setAnnotations(copyStrings(m.getAnnotations()));
        c.setTypeParameters(m.getTypeParameters());
        c.setReturnType(m.getReturnType());
        c.setName(m.getName());
        for (ParamDecl p : m.getParams()) {
            c.getParams().add(param(p));
        }
        c.setThrowsNames(copyStrings(m.getThrowsNames()));
        c.setLeadingComments(copyStrings(m.getLeadingComments()));
        c.setBodyRaw(m.getBodyRaw());
        c.setSignatureStart(m.getSignatureStart());
        c.setBodyStart(m.getBodyStart());
        c.setBodyEnd(m.getBodyEnd());
        return c;
    }

    public static FieldDecl field(FieldDecl f) {
        if (f == null) {
            return null;
        }
        final FieldDecl c = new FieldDecl();
        c.setModifiers(copyStrings(f.getModifiers()));
        c.setAnnotations(copyStrings(f.getAnnotations()));
        c.setType(f.getType());
        c.setName(f.getName());
        c.setInitializerRaw(f.getInitializerRaw());
        c.setLeadingComments(copyStrings(f.getLeadingComments()));
        c.setOffset(f.getOffset());
        c.setAnonymousClass(type(f.getAnonymousClass()));
        return c;
    }

    public static ParamDecl param(ParamDecl p) {
        if (p == null) {
            return null;
        }
        final ParamDecl c = new ParamDecl();
        c.setAnnotations(copyStrings(p.getAnnotations()));
        c.setFinalModifier(p.isFinalModifier());
        c.setType(p.getType());
        c.setName(p.getName());
        c.setVarargs(p.isVarargs());
        c.setOffset(p.getOffset());
        return c;
    }

    public static ImportDecl importDecl(ImportDecl i) {
        if (i == null) {
            return null;
        }
        final ImportDecl c = new ImportDecl();
        c.setName(i.getName());
        c.setStaticImport(i.isStaticImport());
        c.setOffset(i.getOffset());
        return c;
    }

    public static ErrorNode error(ErrorNode e) {
        if (e == null) {
            return null;
        }
        final ErrorNode c = new ErrorNode();
        c.setOffset(e.getOffset());
        c.setMessage(e.getMessage());
        c.setRawText(e.getRawText());
        return c;
    }

    private static List<String> copyStrings(List<String> in) {
        return in == null ? new ArrayList<>() : new ArrayList<>(in);
    }
}
