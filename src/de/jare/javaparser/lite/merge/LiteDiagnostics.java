/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.ErrorNode;
import de.jare.javaparser.lite.FieldDecl;
import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.javaparser.lite.MethodDecl;
import de.jare.javaparser.lite.TypeDecl;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/**
 * Crash map of a lite parse tree (wjj {@code generator-as-model.md} §6.2, crash regions): answers
 * <em>which nodes in a java file crash and which don't</em>. Recovery errors collect in
 * {@link LiteCompilationUnit#getErrors()} (unit level — cannot be localized) and
 * {@link TypeDecl#getErrors()} (type level). A type-level error is attributed to the member whose
 * source extent contains the error offset (method: {@code signatureStart..bodyEnd}, field:
 * {@code offset..}, nested type: its own extent); if none contains it, the error pins the
 * whole type.
 *
 * <p>{@link #crashPaths} yields the full member paths ({@code TypeKey.memberKey}, or just
 * {@code TypeKey} when only the type is pinned) that the {@link LiteThreeWayMerger} must keep
 * verbatim from the user's version — phase-1 member-wise merge instead of skipping the whole file.
 *
 * @author Janusch Rentenatus
 */
public final class LiteDiagnostics {

    private LiteDiagnostics() {
    }

    /** One crash: the affected type, the member key within the type (null = whole type), offset, message. */
    public record NodeDiagnostic(String typeKey, String memberKey, int offset, String message) {
    }

    /**
     * All crash diagnostics of a unit: unit-level errors first (typeKey {@code ""}, memberKey null),
     * then per type (recursively) the errors attributed to members by offset.
     */
    public static List<NodeDiagnostic> of(LiteCompilationUnit unit) {
        final List<NodeDiagnostic> out = new ArrayList<>();
        if (unit == null) {
            return out;
        }
        if (unit.getErrors() != null) {
            for (ErrorNode e : unit.getErrors()) {
                if (e != null) {
                    out.add(new NodeDiagnostic("", null, e.getOffset(), e.getMessage()));
                }
            }
        }
        if (unit.getTypes() != null) {
            for (TypeDecl t : unit.getTypes()) {
                collectType(t, "", out);
            }
        }
        return out;
    }

    private static void collectType(TypeDecl t, String prefix, List<NodeDiagnostic> out) {
        if (t == null) {
            return;
        }
        final String key = LiteNorm.typeKey(t);
        final String path = prefix.isEmpty() ? key : prefix + "." + key;
        if (t.getErrors() != null) {
            for (ErrorNode e : t.getErrors()) {
                if (e == null) {
                    continue;
                }
                final String member = attributeMember(t, e.getOffset());
                out.add(new NodeDiagnostic(path, member, e.getOffset(), e.getMessage()));
            }
        }
        if (t.getNestedTypes() != null) {
            for (TypeDecl n : t.getNestedTypes()) {
                collectType(n, path, out);
            }
        }
    }

    /**
     * The member key of {@code t} responsible for the error at {@code offset}, or null when the
     * error belongs to the type header itself. A member owns the extent
     * {@code [start, nextMemberStart)} (method: {@code signatureStart}, field: {@code offset},
     * nested type: its own start); an error in a gap between members belongs to the member that
     * was being parsed when the failure was raised, i.e. the NEXT member (ceiling).
     */
    static String attributeMember(TypeDecl t, int offset) {
        // members with extents [start, end): method signatureStart..bodyEnd, field offset..next start,
        // nested type bodyStart..bodyEnd
        final List<int[]> extents = new ArrayList<>(); // start, end
        final List<String> keys = new ArrayList<>();
        if (t.getMethods() != null) {
            for (MethodDecl m : t.getMethods()) {
                if (m != null) {
                    extents.add(new int[]{m.getSignatureStart(), m.getBodyEnd() >= 0 ? m.getBodyEnd() : Integer.MAX_VALUE});
                    keys.add(LiteNorm.methodKey(m));
                }
            }
        }
        if (t.getFields() != null) {
            for (FieldDecl f : t.getFields()) {
                if (f != null) {
                    extents.add(new int[]{f.getOffset(), Integer.MAX_VALUE});
                    keys.add(LiteNorm.fieldKey(f));
                }
            }
        }
        if (t.getNestedTypes() != null) {
            for (TypeDecl n : t.getNestedTypes()) {
                if (n != null && n.getBodyStart() >= 0) {
                    extents.add(new int[]{n.getBodyStart(), n.getBodyEnd() >= 0 ? n.getBodyEnd() : Integer.MAX_VALUE});
                    keys.add(LiteNorm.typeKey(n));
                }
            }
        }
        if (extents.isEmpty()) {
            return null;
        }
        // sort members by start; a member owns [start, min(ownEnd, nextStart))
        final Integer[] order = new Integer[extents.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> Integer.compare(extents.get(a)[0], extents.get(b)[0]));
        final int typeEnd = t.getBodyEnd() >= 0 ? t.getBodyEnd() : Integer.MAX_VALUE;
        int floor = -1;
        for (int i = 0; i < order.length; i++) {
            final int start = extents.get(order[i])[0];
            if (start <= offset) {
                floor = i;
            } else {
                break;
            }
        }
        if (floor < 0) {
            return null; // before the first member -> type header region
        }
        final int ownEnd = extents.get(order[floor])[1];
        final int nextStart = floor + 1 < order.length ? extents.get(order[floor + 1])[0] : typeEnd;
        final int end = Math.min(ownEnd, nextStart);
        if (offset < end) {
            return keys.get(order[floor]); // inside the member extent
        }
        // error in the gap after the floor member: the parser was entering the NEXT member
        if (floor + 1 < order.length) {
            return keys.get(order[floor + 1]);
        }
        return null; // after the last member -> type level
    }

    /**
     * Crash paths of a unit (typically {@code theirs}): full member paths {@code TypeKey.memberKey}
     * to pin verbatim, plus bare {@code TypeKey} for type-level errors. Unit-level errors yield
     * the empty path {@code ""} — the caller (MergeEngine) treats those as unlocalizable and
     * skips the whole file.
     */
    public static Set<String> crashPaths(LiteCompilationUnit unit) {
        final Set<String> out = new LinkedHashSet<>();
        for (NodeDiagnostic d : of(unit)) {
            if (d.typeKey().isEmpty()) {
                out.add(""); // unit-level: not localizable
            } else if (d.memberKey() == null) {
                out.add(d.typeKey());
            } else {
                out.add(d.typeKey() + "." + d.memberKey());
            }
        }
        return out;
    }

    /** True when the unit has unit-level (unlocalizable) recovery errors. */
    public static boolean hasUnitErrors(LiteCompilationUnit unit) {
        return unit != null && unit.getErrors() != null && !unit.getErrors().isEmpty();
    }
}
