/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst;

import de.jare.jsoncasted.sst.impl.ByScalar;
import de.jare.jsoncasted.sst.impl.DslComparator;
import java.util.ArrayList;
import java.util.List;

/**
 * Factory for {@link ComparatorSstNode}s over {@link SstNode} (sstnode-konzept.md) - the classic implementations live
 * in {@code de.jare.jsoncasted.sst.impl}. Field-path keys: {@code "a.b"} navigates recursively into sub-objects
 * (dot), {@code "a|b"} is a coalesce (first non-null field wins), a leading {@code '-'} sorts descending, and a
 * list of keys chains fallback levels via {@link ComparatorSstNode#then} (2nd, 3rd key on equality). Scalar
 * comparison is numeric-aware, falls back to string, nulls last. Sorting is stable.
 *
 * @author Janusch Rentenatus
 */
public final class SstNodeComparators {

    private SstNodeComparators() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Comparator by a single field path, e.g. {@code "name"}, {@code "address.city"} or {@code "nick|name"}.
     *
     * @param path the field path key
     * @return the comparator
     */
    public static ComparatorSstNode byFieldPath(String path) {
        final boolean desc = path != null && path.startsWith("-");
        return ByScalar.field(desc ? path.substring(1) : path, desc);
    }

    /**
     * Parses a full DSL spec (levels comma-separated, chained as fallback levels), e.g.
     * {@code "age, -lower(name), tags.@size"} - see {@link de.jare.jsoncasted.sst.impl.DslComparator}.
     *
     * @param spec the DSL spec
     * @return the comparator
     */
    public static ComparatorSstNode bySpec(String spec) {
        return DslComparator.parse(spec);
    }

    /**
     * Multi-key comparator: keys in priority order, {@code '-'} prefix = descending, {@code '|'} = coalesce
     * within one key; on equality the next key decides (fallback chain).
     *
     * @param keys the sort keys, e.g. {@code ["age", "-name"]}
     * @return the chained comparator
     */
    public static ComparatorSstNode byFieldPaths(List<String> keys) {
        final List<String> normalized = new ArrayList<>();
        for (String key : keys) {
            if (key != null && !key.isBlank()) {
                normalized.add(key);
            }
        }
        if (normalized.isEmpty()) {
            return ByScalar.field("name");
        }
        ComparatorSstNode chain = null;
        for (String rawKey : normalized) {
            final boolean desc = rawKey.startsWith("-");
            final String key = desc ? rawKey.substring(1) : rawKey;
            final ComparatorSstNode level = ByScalar.field(key, desc);
            chain = chain == null ? level : chain.then(level);
        }
        return chain;
    }
}
