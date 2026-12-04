/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.jsoncasted.sst;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.lang.JsonResource;
import java.util.ArrayList;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests for {@link SstNodeComparators}: numeric-aware scalar compare, nulls last, coalesce keys, multi-key with
 * descending prefix, field paths through sub-objects, stability.
 *
 * @author Janusch Rentenatus
 */
public class SstNodeComparatorsNGTest {

    private static final String JSON = "{\"items\": [\n"
            + "  {\"name\": \"b\", \"age\": 30, \"addr\": {\"city\": \"Z\"}},\n"
            + "  {\"name\": \"a\", \"age\": 7},\n"
            + "  {\"name\": \"c\"},\n"
            + "  {\"name\": \"d\", \"age\": 7, \"nick\": \"dd\"}\n"
            + "]}\n";

    private static List<SstNode> items() throws Exception {
        final JsonResource res = JsonParserService.parse(JSON, JsonDebugLevel.SIMPLE);
        assertNotNull(res);
        final List<SstNode> out = new ArrayList<>();
        for (de.jare.jsoncasted.diff.DifferableNode child : res.getRoot().child("items").children()) {
            out.add((SstNode) child);
        }
        return out;
    }

    private static List<String> names(List<SstNode> nodes) {
        final List<String> out = new ArrayList<>();
        for (SstNode n : nodes) {
            out.add(n.child("name").asText());
        }
        return out;
    }

    /**
     * Numeric-aware ascending by a LONG field: 7 before 30, missing age (null) last.
     */
    @Test
    public void numericAscendingNullsLast() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        sorted.sort(SstNodeComparators.byFieldPath("age"));
        assertEquals(names(sorted), List.of("a", "d", "b", "c"), "7, 7, 30, null-last");
    }

    /**
     * Descending via '-' prefix; string field.
     */
    @Test
    public void descendingString() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        sorted.sort(SstNodeComparators.byFieldPath("-name"));
        assertEquals(names(sorted), List.of("d", "c", "b", "a"));
    }

    /**
     * Multi-key: primary age asc (nulls last), tie broken by name asc.
     */
    @Test
    public void multiKeyPrimaryThenSecondary() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        sorted.sort(SstNodeComparators.byFieldPaths(List.of("age", "name")));
        assertEquals(names(sorted), List.of("a", "d", "b", "c"), "age 7: a before d by name; 30; then null age c");
    }

    /**
     * Coalesce: sort by "nick|name" - elements with nick use nick, others fall back to name.
     */
    @Test
    public void coalesceKey() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        sorted.sort(SstNodeComparators.byFieldPath("nick|name"));
        assertEquals(names(sorted), List.of("a", "b", "c", "d"), "d sorts by nick 'dd' last: a,b,c,dd");
    }

    /**
     * Field path through a sub-object.
     */
    @Test
    public void fieldPathThroughSubObject() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        sorted.sort(SstNodeComparators.byFieldPath("addr.city"));
        assertEquals(names(sorted).get(0), "b", "only b has addr.city=Z; others null -> last, stable order kept");
        assertEquals(names(sorted), List.of("b", "a", "c", "d"));
    }
}
