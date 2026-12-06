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

    private ByScalar(String field, boolean desc, String fn) {
        super(field, desc, fn);
    }

    /**
     * Ascending type-aware comparator by field path.
     *
     * @param field dot path, '|' coalesce, trailing '@meta' allowed
     * @return the comparator
     */
    public static ByScalar field(String field) {
        return new ByScalar(field, false, null);
    }

    /**
     * Type-aware comparator by field path.
     *
     * @param field dot path, '|' coalesce, trailing '@meta' allowed
     * @param desc true for descending
     * @return the comparator
     */
    public static ByScalar field(String field, boolean desc) {
        return new ByScalar(field, desc, null);
    }

    /**
     * Type-aware comparator by field path with a value function (lower/upper/len/abs).
     *
     * @param field dot path, '|' coalesce, trailing '@meta' allowed
     * @param desc true for descending
     * @param fn function name: null, "lower", "upper", "len", "abs"
     * @return the comparator
     */
    public static ByScalar field(String field, boolean desc, String fn) {
        return new ByScalar(field, desc, fn);
    }

    @Override
    protected int compareValues(SstNode v1, SstNode v2) {
        return compareScalar(v1, v2, true);
    }
}
