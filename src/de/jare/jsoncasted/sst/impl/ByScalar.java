/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.impl;

import de.jare.jsoncasted.sst.SstNode;

/**
 * Type-aware scalar comparison by field path (the generic "just sort it" comparator): numeric when both resolved
 * values are numbers, otherwise string comparison. Dot-recursive path, '|' coalesce, nulls last.
 * e.g. {@code ByScalar.field("age")}.
 *
 * @author Janusch Rentenatus
 */
public final class ByScalar extends AbstractFieldComparator {

    private ByScalar(String field, boolean desc) {
        super(field, desc);
    }

    /**
     * Ascending type-aware comparator by field path.
     *
     * @param field dot path, '|' coalesce
     * @return the comparator
     */
    public static ByScalar field(String field) {
        return new ByScalar(field, false);
    }

    /**
     * Type-aware comparator by field path.
     *
     * @param field dot path, '|' coalesce
     * @param desc true for descending
     * @return the comparator
     */
    public static ByScalar field(String field, boolean desc) {
        return new ByScalar(field, desc);
    }

    @Override
    protected int compareValues(SstNode v1, SstNode v2) {
        final Long l1 = v1.asLong();
        final Long l2 = v2.asLong();
        if (l1 != null && l2 != null) {
            return Long.compare(l1, l2);
        }
        final Double d1 = numeric(v1);
        final Double d2 = numeric(v2);
        if (d1 != null && d2 != null) {
            return Double.compare(d1, d2);
        }
        final String s1 = v1.scalarValue();
        final String s2 = v2.scalarValue();
        return (s1 != null ? s1 : "").compareTo(s2 != null ? s2 : "");
    }

    private static Double numeric(SstNode node) {
        if (node.asNumber() != null) {
            return node.asNumber();
        }
        if (node.asLong() != null) {
            return node.asLong().doubleValue();
        }
        return null;
    }
}
