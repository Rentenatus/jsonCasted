/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.impl;

import de.jare.jsoncasted.lang.JsonNodeType;
import de.jare.jsoncasted.sst.ComparatorSstNode;
import de.jare.jsoncasted.sst.SstNode;

/**
 * Base class of the field-based {@link ComparatorSstNode}s (sstnode-konzept.md). The field is a dot-separated path
 * through sub-objects ({@code "address.city"}); alternatives can be coalesced with {@code '|'} ({@code "nick|name"}:
 * first non-null field of the element wins). Missing/null values sort last (ascending) or first (descending).
 *
 * @author Janusch Rentenatus
 */
public abstract class AbstractFieldComparator implements ComparatorSstNode {

    protected final String field;
    protected final boolean desc;
    protected final String fn;   // null, "lower", "upper", "len", "abs"
    protected String meta;       // trailing '@meta' segment, e.g. "size" - compared via metaNumber/metaString

    protected AbstractFieldComparator(String field, boolean desc) {
        this(field, desc, null);
    }

    protected AbstractFieldComparator(String field, boolean desc, String fn) {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("field must not be blank");
        }
        this.field = field;
        this.desc = desc;
        this.fn = fn;
    }

    @Override
    public int compare(SstNode a, SstNode b) {
        final SstNode v1 = resolve(a);
        final SstNode v2 = resolve(b);
        final int cmp = compareResolved(v1, v2);
        return desc ? -cmp : cmp;
    }

    @Override
    public String key() {
        final String f = fn != null ? fn + "(" + field + ")" : field;
        return (desc ? "-" : "") + f;
    }

    /**
     * Compares the two resolved value nodes; nulls sort last ascending (first descending, via the sign flip in
     * {@link #compare}). When a trailing {@code @meta} segment was resolved, the meta values are compared
     * (metaNumber first, metaString as fallback). Implementations compare non-null values.
     */
    protected int compareResolved(SstNode v1, SstNode v2) {
        if (v1 == null && v2 == null) {
            return 0;
        }
        if (v1 == null) {
            return 1; // nulls last (flipped to first when descending)
        }
        if (v2 == null) {
            return -1;
        }
        if (meta != null) {
            final Long m1 = v1.metaNumber(meta);
            final Long m2 = v2.metaNumber(meta);
            if (m1 != null || m2 != null) {
                if (m1 == null) {
                    return 1;
                }
                if (m2 == null) {
                    return -1;
                }
                return Long.compare(m1, m2);
            }
            final String t1 = v1.metaString(meta);
            final String t2 = v2.metaString(meta);
            return (t1 != null ? t1 : "").compareTo(t2 != null ? t2 : "");
        }
        return compareValues(v1, v2);
    }

    /**
     * Compares two non-null resolved value nodes.
     *
     * @param v1 first value node
     * @param v2 second value node
     * @return the comparison result
     */
    protected abstract int compareValues(SstNode v1, SstNode v2);

    // ---- value helpers with fn support ----

    protected static Double numOf(SstNode v) {
        if (v.asNumber() != null) {
            return v.asNumber();
        }
        if (v.asLong() != null) {
            return v.asLong().doubleValue();
        }
        return null;
    }

    protected static String textOf(SstNode v) {
        final String s = v.scalarValue();
        return s != null ? s : "";
    }

    /** Applies the string fn (lower/upper) to a text value. */
    protected String strFn(String s) {
        if (s == null) {
            return "";
        }
        if ("lower".equals(fn)) {
            return s.toLowerCase();
        }
        if ("upper".equals(fn)) {
            return s.toUpperCase();
        }
        return s;
    }

    /** Applies the numeric fn (abs) to a number value. */
    protected static Double numFn(String fn, Double d) {
        // Double.valueOf keeps the ternary reference-typed - a bare Math.abs(d) would unbox d unconditionally
        return d != null && "abs".equals(fn) ? Double.valueOf(Math.abs(d)) : d;
    }

    /**
     * Shared scalar compare with fn: "len" compares text lengths, "abs" absolute numbers, numeric-aware otherwise,
     * string fallback with lower/upper.
     */
    protected final int compareScalar(SstNode v1, SstNode v2, boolean numericFirst) {
        if ("len".equals(fn)) {
            return Integer.compare(textOf(v1).length(), textOf(v2).length());
        }
        if (numericFirst) {
            final Double d1 = numFn(fn, numOf(v1));
            final Double d2 = numFn(fn, numOf(v2));
            if (d1 != null && d2 != null) {
                return Double.compare(d1, d2);
            }
        }
        return strFn(textOf(v1)).compareTo(strFn(textOf(v2)));
    }

    /**
     * Resolves the field against an element: {@code '|'} parts are tried in order (coalesce), each part is a
     * dot-separated path through sub-objects via {@link SstNode#child(String)}; a trailing {@code '@meta'}
     * segment switches to meta comparison of the resolved node. An explicit JSON null counts as missing.
     *
     * @param element the element node, may be null
     * @return the first non-null resolved node, or null
     */
    protected final SstNode resolve(SstNode element) {
        if (element == null) {
            return null;
        }
        for (String part : field.split("\\|")) {
            SstNode current = element;
            meta = null;
            for (String segment : part.split("\\.")) {
                if (segment.isEmpty()) {
                    continue;
                }
                if (segment.startsWith("@")) {
                    meta = segment.substring(1);
                    break; // meta applies to the node resolved so far
                }
                current = current != null ? current.child(segment) : null;
            }
            // an explicit JSON null counts as missing: coalesce continues, nulls-last applies
            if (current != null && current.nodeType() != JsonNodeType.NULL) {
                return current;
            }
        }
        return null;
    }
}
