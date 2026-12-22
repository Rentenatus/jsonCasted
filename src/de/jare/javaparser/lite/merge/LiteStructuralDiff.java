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
import de.jare.javaparser.lite.TypeDecl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Two-way structural diff of two lite parse trees at signature level (wjj
 * {@code docs/concepts/generator-as-model.md} §6.2). Use case: diff the generated target file (ours)
 * against the user-edited file (theirs) — or base against ours — to see what the generator added,
 * removed or changed. Bodies compare whitespace-insensitively ({@link LiteNorm#normWs}), which is safe
 * because the parser guarantees brace-balanced bodies. The result feeds the wjj diff view (lite trees
 * rendered as JSON) and the {@link LiteThreeWayMerger}.
 *
 * @author Janusch Rentenatus
 */
public final class LiteStructuralDiff {

    private LiteStructuralDiff() {
    }

    /**
     * Diff {@code a} → {@code b} member by member. Type members carry a path prefix
     * ({@code T:CLASS:Foo.M:bar(int)}) so nested members are distinguishable.
     */
    public static List<MemberDiff> diff(LiteCompilationUnit a, LiteCompilationUnit b) {
        final List<MemberDiff> out = new ArrayList<>();
        diffTypes(indexTypes(a), indexTypes(b), "", out);
        return out;
    }

    private static Map<String, TypeDecl> indexTypes(LiteCompilationUnit unit) {
        final Map<String, TypeDecl> map = new LinkedHashMap<>();
        if (unit != null && unit.getTypes() != null) {
            for (TypeDecl t : unit.getTypes()) {
                if (t != null) {
                    map.put(LiteNorm.typeKey(t), t);
                }
            }
        }
        return map;
    }

    private static void diffTypes(Map<String, TypeDecl> a, Map<String, TypeDecl> b, String prefix,
            List<MemberDiff> out) {
        for (Map.Entry<String, TypeDecl> e : b.entrySet()) {
            final TypeDecl ta = a.get(e.getKey());
            if (ta == null) {
                out.add(new MemberDiff(prefix + e.getKey(), MemberDiff.ChangeType.ADDED, MemberDiff.Part.NONE));
                continue;
            }
            final String path = prefix + e.getKey() + ".";
            if (!LiteNorm.typeSig(ta).equals(LiteNorm.typeSig(e.getValue()))) {
                out.add(new MemberDiff(prefix + e.getKey(), MemberDiff.ChangeType.MODIFIED, MemberDiff.Part.SIGNATURE));
            }
            diffMethods(indexMethods(ta), indexMethods(e.getValue()), path, out);
            diffFields(indexFields(ta), indexFields(e.getValue()), path, out);
            diffTypes(indexNested(ta), indexNested(e.getValue()), path, out);
        }
        for (String key : a.keySet()) {
            if (!b.containsKey(key)) {
                out.add(new MemberDiff(prefix + key, MemberDiff.ChangeType.REMOVED, MemberDiff.Part.NONE));
            }
        }
    }

    private static Map<String, MethodDecl> indexMethods(TypeDecl t) {
        final Map<String, MethodDecl> map = new LinkedHashMap<>();
        if (t.getMethods() != null) {
            for (MethodDecl m : t.getMethods()) {
                if (m != null) {
                    map.put(LiteNorm.methodKey(m), m);
                }
            }
        }
        return map;
    }

    private static Map<String, FieldDecl> indexFields(TypeDecl t) {
        final Map<String, FieldDecl> map = new LinkedHashMap<>();
        if (t.getFields() != null) {
            for (FieldDecl f : t.getFields()) {
                if (f != null) {
                    map.put(LiteNorm.fieldKey(f), f);
                }
            }
        }
        return map;
    }

    private static Map<String, TypeDecl> indexNested(TypeDecl t) {
        final Map<String, TypeDecl> map = new LinkedHashMap<>();
        if (t.getNestedTypes() != null) {
            for (TypeDecl n : t.getNestedTypes()) {
                if (n != null) {
                    map.put(LiteNorm.typeKey(n), n);
                }
            }
        }
        return map;
    }

    private static void diffMethods(Map<String, MethodDecl> a, Map<String, MethodDecl> b, String prefix,
            List<MemberDiff> out) {
        for (Map.Entry<String, MethodDecl> e : b.entrySet()) {
            final MethodDecl ma = a.get(e.getKey());
            final String key = prefix + e.getKey();
            if (ma == null) {
                out.add(new MemberDiff(key, MemberDiff.ChangeType.ADDED, MemberDiff.Part.NONE));
                continue;
            }
            final boolean sig = !LiteNorm.methodSig(ma).equals(LiteNorm.methodSig(e.getValue()));
            final boolean body = !LiteNorm.methodBody(ma).equals(LiteNorm.methodBody(e.getValue()));
            if (sig || body) {
                out.add(new MemberDiff(key, MemberDiff.ChangeType.MODIFIED,
                        sig && body ? MemberDiff.Part.SIGNATURE_AND_BODY : sig ? MemberDiff.Part.SIGNATURE : MemberDiff.Part.BODY));
            }
        }
        for (String key : a.keySet()) {
            if (!b.containsKey(key)) {
                out.add(new MemberDiff(prefix + key, MemberDiff.ChangeType.REMOVED, MemberDiff.Part.NONE));
            }
        }
    }

    private static void diffFields(Map<String, FieldDecl> a, Map<String, FieldDecl> b, String prefix,
            List<MemberDiff> out) {
        for (Map.Entry<String, FieldDecl> e : b.entrySet()) {
            final FieldDecl fa = a.get(e.getKey());
            final String key = prefix + e.getKey();
            if (fa == null) {
                out.add(new MemberDiff(key, MemberDiff.ChangeType.ADDED, MemberDiff.Part.NONE));
                continue;
            }
            final boolean sig = !LiteNorm.fieldSig(fa).equals(LiteNorm.fieldSig(e.getValue()));
            final boolean init = !LiteNorm.fieldInit(fa).equals(LiteNorm.fieldInit(e.getValue()));
            if (sig || init) {
                out.add(new MemberDiff(key, MemberDiff.ChangeType.MODIFIED,
                        sig && init ? MemberDiff.Part.SIGNATURE_AND_BODY : sig ? MemberDiff.Part.SIGNATURE : MemberDiff.Part.BODY));
            }
        }
        for (String key : a.keySet()) {
            if (!b.containsKey(key)) {
                out.add(new MemberDiff(prefix + key, MemberDiff.ChangeType.REMOVED, MemberDiff.Part.NONE));
            }
        }
    }
}
