/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.FieldDecl;
import de.jare.javaparser.lite.ImportDecl;
import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.javaparser.lite.MethodDecl;
import de.jare.javaparser.lite.TypeDecl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Deterministic three-way structured merge of lite parse trees (wjj
 * {@code docs/concepts/generator-as-model.md} §6.2, jc {@code docs/concepts/generation-levels.md} §4) —
 * the phase-1 merge engine core, without the LLM/agent fallback (phase 2). No text merge, no
 * {@code @generated} markers: members are matched by signature key, bodies compare
 * whitespace-insensitively ({@link LiteNorm}).
 *
 * <p>Rules per member (base = sidecar of the last generator emission, ours = newly generated,
 * theirs = current user-edited file):
 * <ul>
 *   <li>added by gen (in ours, not in base) → insert</li>
 *   <li>removed by gen (in base, not in ours) and untouched by user → really delete</li>
 *   <li>removed by gen but changed by user → conflict, keep user + report</li>
 *   <li>changed by gen, user untouched → take gen</li>
 *   <li>changed by both → conflict, keep user + report (phase 1); {@code OPEN} only with
 *       {@code settings.agentMerge} (phase 2)</li>
 *   <li>added/changed only by user → keep user</li>
 * </ul>
 *
 * <p>With {@code base == null} the merge is <b>additive-only</b> (§6.3 fallback): insertions, never
 * deletions/overwrites. The caller renders via {@code JavaLitePrinter} and must re-parse the result —
 * the generator never leaves non-compilable code behind.
 *
 * @author Janusch Rentenatus
 */
public final class LiteThreeWayMerger {

    private LiteThreeWayMerger() {
    }

    /**
     * Merge base/ours/theirs into a new unit. {@code base} may be null (additive-only).
     * {@code ours}/{@code theirs} must be non-null and error-free (the file-level MergeEngine checks
     * {@link LiteNorm#hasErrors} and applies the abort policy).
     */
    public static MergeResult merge(LiteCompilationUnit base, LiteCompilationUnit ours, LiteCompilationUnit theirs) {
        if (ours == null || theirs == null) {
            throw new IllegalArgumentException("ours and theirs must not be null");
        }
        final List<MergeConflict> conflicts = new ArrayList<>();
        final boolean additiveOnly = base == null;

        final LiteCompilationUnit merged = new LiteCompilationUnit();
        final String pkg = ours.getPackageName() != null && !ours.getPackageName().isBlank()
                ? ours.getPackageName() : theirs.getPackageName();
        merged.setPackageName(pkg);
        merged.setSourceFile(theirs.getSourceFile());
        merged.setImports(mergeImports(ours, theirs));
        merged.setErrors(theirs.getErrors() != null ? new ArrayList<>(theirs.getErrors()) : new ArrayList<>());
        // crash regions of the user file: members/types overlapping a lite-parser ErrorNode are
        // pinned verbatim to theirs (LiteDiagnostics) instead of being merged or skipping the file
        final Set<String> crash = LiteDiagnostics.crashPaths(theirs);
        merged.setTypes(mergeTypes(
                base == null ? null : base.getTypes(),
                ours.getTypes(),
                theirs.getTypes(),
                "",
                conflicts,
                crash));
        return new MergeResult(merged, conflicts, additiveOnly);
    }

    /** union of imports: user's imports first (their order), gen-added ones appended in gen order. */
    private static List<ImportDecl> mergeImports(LiteCompilationUnit ours, LiteCompilationUnit theirs) {
        final Map<String, ImportDecl> byKey = new LinkedHashMap<>();
        if (theirs.getImports() != null) {
            for (ImportDecl i : theirs.getImports()) {
                if (i != null) {
                    byKey.put(importKey(i), i);
                }
            }
        }
        if (ours.getImports() != null) {
            for (ImportDecl i : ours.getImports()) {
                if (i != null) {
                    byKey.putIfAbsent(importKey(i), i);
                }
            }
        }
        return new ArrayList<>(byKey.values());
    }

    private static String importKey(ImportDecl i) {
        return (i.isStaticImport() ? "static " : "") + i.getName();
    }

    // ------------------------------------------------------------------
    // types
    // ------------------------------------------------------------------

    private static List<TypeDecl> mergeTypes(List<TypeDecl> base, List<TypeDecl> ours, List<TypeDecl> theirs,
            String prefix, List<MergeConflict> conflicts, Set<String> crash) {
        final Map<String, TypeDecl> bm = index(base, LiteNorm::typeKey);
        final Map<String, TypeDecl> om = index(ours, LiteNorm::typeKey);
        final Map<String, TypeDecl> tm = index(theirs, LiteNorm::typeKey);
        final List<TypeDecl> result = new ArrayList<>();
        final Set<String> done = new LinkedHashSet<>();
        if (theirs != null) {
            for (TypeDecl t : theirs) {
                if (t == null) {
                    continue;
                }
                final String k = LiteNorm.typeKey(t);
                done.add(k);
                final TypeDecl r = decideType(k, bm.get(k), om.get(k), t, prefix, conflicts, crash);
                if (r != null) {
                    result.add(r);
                }
            }
        }
        if (ours != null) {
            for (TypeDecl o : ours) {
                if (o == null) {
                    continue;
                }
                final String k = LiteNorm.typeKey(o);
                if (done.contains(k)) {
                    continue;
                }
                final TypeDecl r = decideType(k, bm.get(k), o, tm.get(k), prefix, conflicts, crash);
                if (r != null) {
                    result.add(r);
                }
            }
        }
        return result;
    }

    private static TypeDecl decideType(String key, TypeDecl b, TypeDecl o, TypeDecl t, String prefix,
            List<MergeConflict> conflicts, Set<String> crash) {
        final String path = prefix + key;
        if (t != null && crash.contains(path)) {
            // the user's type (header region) has parse errors: pin it verbatim, never merge into it
            conflicts.add(new MergeConflict(path, MergeConflict.Rule.CRASH_REGION,
                    MergeConflict.Resolution.KEEP_USER, "type region has lite-parser recovery errors — pinned to user version"));
            return t;
        }
        if (o != null) {
            if (b == null) {
                if (t == null) {
                    return o; // added by gen
                }
                // no base, both sides have the type: merge members additively (never delete without base),
                // conflict only when the type headers differ
                if (!LiteNorm.typeSig(o).equals(LiteNorm.typeSig(t))) {
                    conflicts.add(new MergeConflict(path, MergeConflict.Rule.BOTH_ADDED,
                            MergeConflict.Resolution.KEEP_USER,
                            "gen and user added the same type with different headers"));
                }
                return mergeType(null, o, t, path, conflicts, crash);
            }
            // type-level conflicts are about the HEADER only (extends/implements/annotations/…) —
            // member changes are merged member-wise below, not a type conflict
            final boolean genSigChanged = !LiteNorm.typeSig(o).equals(LiteNorm.typeSig(b));
            if (t == null) {
                if (!genSigChanged && typeEquals(o, b)) {
                    return null; // user deleted, gen unchanged -> delete
                }
                conflicts.add(new MergeConflict(path, MergeConflict.Rule.GEN_CHANGED_USER_DELETED,
                        MergeConflict.Resolution.KEEP_USER, "gen changed the type, user deleted it -> kept deleted"));
                return null;
            }
            final boolean userSigChanged = !LiteNorm.typeSig(t).equals(LiteNorm.typeSig(b));
            if (genSigChanged && userSigChanged) {
                conflicts.add(new MergeConflict(path, MergeConflict.Rule.BOTH_CHANGED,
                        MergeConflict.Resolution.KEEP_USER, "gen changed the type header, user changed it too"));
            }
            return mergeType(b, o, t, path, conflicts, crash);
        }
        if (b != null) {
            // removed by gen
            if (t == null) {
                return null; // removed by both
            }
            if (!typeEquals(t, b)) {
                conflicts.add(new MergeConflict(path, MergeConflict.Rule.REMOVED_BY_GEN_USER_CHANGED,
                        MergeConflict.Resolution.KEEP_USER, "gen removed the type, user changed it -> kept user's"));
                return t;
            }
            return null; // safe delete
        }
        return t; // user-added
    }

    /** full structural equality of two types (header + members, bodies whitespace-insensitive). */
    static boolean typeEquals(TypeDecl a, TypeDecl b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        if (!LiteNorm.typeSig(a).equals(LiteNorm.typeSig(b))) {
            return false;
        }
        return membersEqual(a.getMethods(), b.getMethods(), LiteNorm::methodKey, LiteNorm::methodSig, LiteNorm::methodBody)
                && membersEqual(a.getFields(), b.getFields(), LiteNorm::fieldKey, LiteNorm::fieldSig, LiteNorm::fieldInit)
                && nestedEqual(a.getNestedTypes(), b.getNestedTypes());
    }

    private static boolean nestedEqual(List<TypeDecl> a, List<TypeDecl> b) {
        final Map<String, TypeDecl> am = index(a, LiteNorm::typeKey);
        final Map<String, TypeDecl> bm = index(b, LiteNorm::typeKey);
        if (!am.keySet().equals(bm.keySet())) {
            return false;
        }
        for (Map.Entry<String, TypeDecl> e : am.entrySet()) {
            if (!typeEquals(e.getValue(), bm.get(e.getKey()))) {
                return false;
            }
        }
        return true;
    }

    /** merge one type that exists in all three (or gen+user) versions; result starts from the user's copy. */
    private static TypeDecl mergeType(TypeDecl b, TypeDecl o, TypeDecl t, String path, List<MergeConflict> conflicts, Set<String> crash) {
        final TypeDecl merged = shallowCopy(t != null ? t : o);
        if (b != null && o != null && t != null) {
            final boolean genSigChanged = !LiteNorm.typeSig(o).equals(LiteNorm.typeSig(b));
            final boolean userSigChanged = !LiteNorm.typeSig(t).equals(LiteNorm.typeSig(b));
            if (genSigChanged && !userSigChanged) {
                // take gen's header (extends/implements/annotations/…), keep user's comments and members
                merged.setKind(o.getKind());
                merged.setModifiers(new ArrayList<>(o.getModifiers()));
                merged.setAnnotations(new ArrayList<>(o.getAnnotations()));
                merged.setTypeParameters(o.getTypeParameters());
                merged.setHeaderParamsRaw(o.getHeaderParamsRaw());
                merged.setExtendsName(o.getExtendsName());
                merged.setImplementsNames(new ArrayList<>(o.getImplementsNames()));
            }
        }
        merged.setMethods(mergeMembers(
                b == null ? null : b.getMethods(), o == null ? null : o.getMethods(),
                t == null ? null : t.getMethods(), path + ".",
                LiteNorm::methodKey, LiteNorm::methodSig, LiteNorm::methodBody, conflicts, crash));
        merged.setFields(mergeMembers(
                b == null ? null : b.getFields(), o == null ? null : o.getFields(),
                t == null ? null : t.getFields(), path + ".",
                LiteNorm::fieldKey, LiteNorm::fieldSig, LiteNorm::fieldInit, conflicts, crash));
        merged.setNestedTypes(mergeTypes(
                b == null ? null : b.getNestedTypes(), o == null ? null : o.getNestedTypes(),
                t == null ? null : t.getNestedTypes(), path + ".", conflicts, crash));
        return merged;
    }

    private static TypeDecl shallowCopy(TypeDecl src) {
        final TypeDecl c = new TypeDecl();
        c.setKind(src.getKind());
        c.setName(src.getName());
        c.setModifiers(new ArrayList<>(src.getModifiers()));
        c.setAnnotations(new ArrayList<>(src.getAnnotations()));
        c.setTypeParameters(src.getTypeParameters());
        c.setHeaderParamsRaw(src.getHeaderParamsRaw());
        c.setExtendsName(src.getExtendsName());
        c.setImplementsNames(new ArrayList<>(src.getImplementsNames()));
        c.setLeadingComments(new ArrayList<>(src.getLeadingComments()));
        c.setMethods(new ArrayList<>());
        c.setFields(new ArrayList<>());
        c.setNestedTypes(new ArrayList<>());
        c.setErrors(src.getErrors() != null ? new ArrayList<>(src.getErrors()) : new ArrayList<>());
        return c;
    }

    // ------------------------------------------------------------------
    // generic member merge (methods / fields)
    // ------------------------------------------------------------------

    private static <M> List<M> mergeMembers(List<M> base, List<M> ours, List<M> theirs, String prefix,
            Function<M, String> keyOf, Function<M, String> sigOf, Function<M, String> bodyOf,
            List<MergeConflict> conflicts, Set<String> crash) {
        final Map<String, M> bm = index(base, keyOf);
        final Map<String, M> om = index(ours, keyOf);
        final Map<String, M> tm = index(theirs, keyOf);
        final List<M> result = new ArrayList<>();
        final Set<String> done = new LinkedHashSet<>();
        if (theirs != null) {
            for (M t : theirs) {
                if (t == null) {
                    continue;
                }
                final String k = keyOf.apply(t);
                done.add(k);
                final M r = decide(k, bm.get(k), om.get(k), t, prefix, sigOf, bodyOf, conflicts, crash);
                if (r != null) {
                    result.add(r);
                }
            }
        }
        if (ours != null) {
            for (M o : ours) {
                if (o == null) {
                    continue;
                }
                final String k = keyOf.apply(o);
                if (done.contains(k)) {
                    continue;
                }
                final M r = decide(k, bm.get(k), o, tm.get(k), prefix, sigOf, bodyOf, conflicts, crash);
                if (r != null) {
                    result.add(r);
                }
            }
        }
        return result;
    }

    private static <M> M decide(String key, M b, M o, M t, String prefix,
            Function<M, String> sigOf, Function<M, String> bodyOf, List<MergeConflict> conflicts,
            Set<String> crash) {
        final String path = prefix + key;
        if (t != null && crash.contains(path)) {
            // the user's member overlaps a lite-parser ErrorNode: pin it verbatim, never merge into it
            conflicts.add(new MergeConflict(path, MergeConflict.Rule.CRASH_REGION,
                    MergeConflict.Resolution.KEEP_USER, "member region has lite-parser recovery errors — pinned to user version"));
            return t;
        }
        if (o != null) {
            if (b == null) {
                if (t == null) {
                    return o; // added by gen
                }
                if (sigOf.apply(o).equals(sigOf.apply(t)) && bodyOf.apply(o).equals(bodyOf.apply(t))) {
                    return t; // both added, identical
                }
                conflicts.add(new MergeConflict(path, MergeConflict.Rule.BOTH_ADDED,
                        MergeConflict.Resolution.KEEP_USER, "gen and user added the same member differently"));
                return t;
            }
            final boolean genChanged = !sigOf.apply(o).equals(sigOf.apply(b)) || !bodyOf.apply(o).equals(bodyOf.apply(b));
            if (t == null) {
                if (!genChanged) {
                    return null; // user deleted, gen unchanged -> delete
                }
                conflicts.add(new MergeConflict(path, MergeConflict.Rule.GEN_CHANGED_USER_DELETED,
                        MergeConflict.Resolution.KEEP_USER, "gen changed the member, user deleted it -> kept deleted"));
                return null;
            }
            final boolean userChanged = !sigOf.apply(t).equals(sigOf.apply(b)) || !bodyOf.apply(t).equals(bodyOf.apply(b));
            if (!genChanged) {
                return t;
            }
            if (!userChanged) {
                return o; // take gen
            }
            conflicts.add(new MergeConflict(path, MergeConflict.Rule.BOTH_CHANGED,
                    MergeConflict.Resolution.KEEP_USER, "gen and user changed the member -> kept user's"));
            return t;
        }
        if (b != null) {
            // removed by gen
            if (t == null) {
                return null; // removed by both
            }
            final boolean userChanged = !sigOf.apply(t).equals(sigOf.apply(b)) || !bodyOf.apply(t).equals(bodyOf.apply(b));
            if (!userChanged) {
                return null; // safe delete
            }
            conflicts.add(new MergeConflict(path, MergeConflict.Rule.REMOVED_BY_GEN_USER_CHANGED,
                    MergeConflict.Resolution.KEEP_USER, "gen removed the member, user changed it -> kept user's"));
            return t;
        }
        return t; // user-added
    }

    // ------------------------------------------------------------------

    private static <M> Map<String, M> index(List<M> list, Function<M, String> keyOf) {
        final Map<String, M> map = new LinkedHashMap<>();
        if (list != null) {
            for (M m : list) {
                if (m != null) {
                    map.put(keyOf.apply(m), m);
                }
            }
        }
        return map;
    }

    private static <M> boolean membersEqual(List<M> a, List<M> b, Function<M, String> keyOf,
            Function<M, String> sigOf, Function<M, String> bodyOf) {
        final Map<String, M> am = index(a, keyOf);
        final Map<String, M> bm = index(b, keyOf);
        if (!am.keySet().equals(bm.keySet())) {
            return false;
        }
        for (Map.Entry<String, M> e : am.entrySet()) {
            final M other = bm.get(e.getKey());
            if (!sigOf.apply(e.getValue()).equals(sigOf.apply(other))
                    || !bodyOf.apply(e.getValue()).equals(bodyOf.apply(other))) {
                return false;
            }
        }
        return true;
    }
}
