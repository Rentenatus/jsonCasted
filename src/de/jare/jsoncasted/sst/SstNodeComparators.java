/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Comparators over {@link SstNode} (sstnode-konzept.md) - they run on parse nodes (jc) and edit nodes (jce)
 * alike. Field-path keys: {@code "a/b"} navigates into sub-objects, {@code "a|b"} is a coalesce (first non-null
 * field of the element wins), a leading {@code '-'} sorts descending, and a list of keys sorts multi-level
 * (primary first, ties broken by the next key). Scalar comparison is numeric-aware (LONG/LONG compares as long,
 * otherwise numeric as double), falls back to string comparison, and nulls sort last. Sorting is stable.
 *
 * @author Janusch Rentenatus
 */
public final class SstNodeComparators {

    private SstNodeComparators() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Comparator by a single field path, e.g. {@code "name"} or {@code "address/city"} or {@code "a|b"}.
     *
     * @param path the field path key
     * @return the comparator
     */
    public static Comparator<SstNode> byFieldPath(String path) {
        return byFieldPaths(List.of(path));
    }

    /**
     * Multi-key comparator: keys in priority order, {@code '-'} prefix = descending, {@code '|'} = coalesce
     * within one key.
     *
     * @param keys the sort keys, e.g. {@code ["type", "-name"]}
     * @return the comparator
     */
    public static Comparator<SstNode> byFieldPaths(List<String> keys) {
        final List<String> normalized = new ArrayList<>();
        for (String key : keys) {
            if (key != null && !key.isBlank()) {
                normalized.add(key);
            }
        }
        return (n1, n2) -> {
            for (String rawKey : normalized) {
                final boolean desc = rawKey.startsWith("-");
                final String key = desc ? rawKey.substring(1) : rawKey;
                final int cmp = compareKey(n1, n2, key);
                if (cmp != 0) {
                    return desc ? -cmp : cmp;
                }
            }
            return 0;
        };
    }

    private static int compareKey(SstNode n1, SstNode n2, String key) {
        final SstNode v1 = resolveCoalesce(n1, key);
        final SstNode v2 = resolveCoalesce(n2, key);
        if (v1 == null && v2 == null) {
            return 0;
        }
        if (v1 == null) {
            return 1; // nulls last
        }
        if (v2 == null) {
            return -1;
        }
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

    /**
     * Resolves one key against an element: {@code '|'} parts are tried in order (coalesce), each part is a
     * {@code '/'} field path through sub-objects.
     *
     * @param element the element node
     * @param key the key without the '-' prefix
     * @return the first non-null resolved node, or null
     */
    private static SstNode resolveCoalesce(SstNode element, String key) {
        if (element == null) {
            return null;
        }
        for (String part : key.split("\\|")) {
            SstNode current = element;
            for (String segment : part.split("/")) {
                if (segment.isEmpty()) {
                    continue;
                }
                current = current != null ? current.child(segment) : null;
            }
            if (current != null) {
                return current;
            }
        }
        return null;
    }
}
