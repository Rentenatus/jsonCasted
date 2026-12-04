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

    protected AbstractFieldComparator(String field, boolean desc) {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("field must not be blank");
        }
        this.field = field;
        this.desc = desc;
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
        return (desc ? "-" : "") + field;
    }

    /**
     * Compares the two resolved value nodes; nulls sort last ascending (first descending, via the sign flip in
     * {@link #compare}). Implementations compare non-null values.
     *
     * @param v1 resolved value of the first element, may be null
     * @param v2 resolved value of the second element, may be null
     * @return the comparison result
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

    /**
     * Resolves the field against an element: {@code '|'} parts are tried in order (coalesce), each part is a
     * dot-separated path through sub-objects via {@link SstNode#child(String)}.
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
            for (String segment : part.split("\\.")) {
                if (segment.isEmpty()) {
                    continue;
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
