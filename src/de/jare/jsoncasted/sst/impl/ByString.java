/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.impl;

import de.jare.jsoncasted.sst.SstNode;

/**
 * String comparison by a (dot-recursive, coalesce-able) field path, e.g. {@code ByString.field("name")} or
 * {@code ByString.field("-address/city")} - wait, the '-' prefix belongs to the factory; use
 * {@link #field(String, boolean)}. Nulls sort last.
 *
 * @author Janusch Rentenatus
 */
public final class ByString extends AbstractFieldComparator {

    private ByString(String field, boolean desc) {
        super(field, desc);
    }

    /**
     * Ascending string comparator by field path.
     *
     * @param field dot path, '|' coalesce, e.g. {@code "name"} or {@code "nick|name"}
     * @return the comparator
     */
    public static ByString field(String field) {
        return new ByString(field, false);
    }

    /**
     * String comparator by field path.
     *
     * @param field dot path, '|' coalesce
     * @param desc true for descending
     * @return the comparator
     */
    public static ByString field(String field, boolean desc) {
        return new ByString(field, desc);
    }

    @Override
    protected int compareValues(SstNode v1, SstNode v2) {
        final String s1 = v1.asText() != null ? v1.asText() : (v1.scalarValue() != null ? v1.scalarValue() : "");
        final String s2 = v2.asText() != null ? v2.asText() : (v2.scalarValue() != null ? v2.scalarValue() : "");
        return s1.compareTo(s2);
    }
}
