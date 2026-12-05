/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.impl;

import de.jare.jsoncasted.sst.ComparatorSstNode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser for the declarative comparator DSL (sstnode-konzept.md) - a project registers its own comparators as
 * plain spec strings, jc interprets them, no classes or jars are loaded:
 *
 * <pre>
 * spec  := level (',' level)*            // levels chain via then(): 2nd/3rd fallback on equality
 * level := '-'? fn? path                 // '-' = descending
 * fn    := 'lower' | 'upper' | 'len' | 'abs'   as fn(path)
 * path  := segment ('|' segment)* ('.' segment)*   // '|' = coalesce, '.' = sub-object, '@meta' = meta of resolved node
 * </pre>
 *
 * Examples: {@code "age"}, {@code "-name"}, {@code "addr.city"}, {@code "nick|name"}, {@code "tags.@size"},
 * {@code "lower(name)"}, {@code "age, -name"}.
 *
 * @author Janusch Rentenatus
 */
public final class DslComparator {

    private static final Pattern FN = Pattern.compile("([a-z]+)\\((.*)\\)\\s*$");

    private DslComparator() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Parses a DSL spec into a {@link ComparatorSstNode} (levels chained via {@link ComparatorSstNode#then}).
     *
     * @param spec the spec, e.g. {@code "age, -lower(name), tags.@size"}
     * @return the comparator, never null
     * @throws IllegalArgumentException on malformed spec
     */
    public static ComparatorSstNode parse(String spec) {
        if (spec == null || spec.isBlank()) {
            throw new IllegalArgumentException("empty comparator spec");
        }
        ComparatorSstNode chain = null;
        for (String level : splitTopLevel(spec)) {
            final ComparatorSstNode next = parseLevel(level.trim());
            chain = chain == null ? next : chain.then(next);
        }
        return chain;
    }

    private static ComparatorSstNode parseLevel(String level) {
        boolean desc = level.startsWith("-");
        String rest = desc ? level.substring(1) : level;
        String fn = null;
        final Matcher m = FN.matcher(rest);
        if (m.matches()) {
            fn = m.group(1);
            if (!fn.equals("lower") && !fn.equals("upper") && !fn.equals("len") && !fn.equals("abs")) {
                throw new IllegalArgumentException("unknown fn '" + fn + "' in spec level '" + level + "'");
            }
            rest = m.group(2);
        }
        if (rest.isBlank()) {
            throw new IllegalArgumentException("empty path in spec level '" + level + "'");
        }
        return ByScalar.field(rest, desc, fn);
    }

    /**
     * Splits on top-level commas (commas inside fn(...) parentheses do not split).
     */
    private static List<String> splitTopLevel(String spec) {
        final List<String> out = new ArrayList<>();
        int depth = 0;
        final StringBuilder cur = new StringBuilder();
        for (int i = 0; i < spec.length(); i++) {
            final char c = spec.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            }
            if (c == ',' && depth == 0) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }
}
