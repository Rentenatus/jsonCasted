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
import de.jare.jsoncasted.sst.impl.DslComparator;
import java.util.ArrayList;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests for the declarative comparator DSL ({@link DslComparator}): levels, descending, dot paths, coalesce,
 * meta ({@code @size}), functions (lower/upper/len/abs), fallback chaining, malformed specs. Also covers the
 * meta pass-through on SstNode (metaNumber size/length/type, metaString literal).
 *
 * @author Janusch Rentenatus
 */
public class DslComparatorNGTest {

    private static final String JSON = "{\"items\": [\n"
            + "  {\"name\": \"Beta\", \"age\": 30, \"tags\": [\"x\", \"y\"]},\n"
            + "  {\"name\": \"alpha\", \"age\": 7},\n"
            + "  {\"name\": \"Gamma\", \"age\": 7, \"tags\": [\"x\"]}\n"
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
     * Meta pass-through on parse nodes: size of the items array, length of a scalar, type ordinal, literal.
     */
    @Test
    public void metaPassThroughOnParseNodes() throws Exception {
        final JsonResource res = JsonParserService.parse(JSON, JsonDebugLevel.SIMPLE);
        final SstNode items = res.getRoot().child("items");
        assertEquals(items.metaNumber("size"), Long.valueOf(3L), "array size as number");
        final SstNode first = (SstNode) items.children().get(0);
        final SstNode firstName = first.child("name");
        assertNotNull(firstName);
        assertEquals(firstName.metaNumber("length"), Long.valueOf(4L), "scalar text length");
        assertEquals(firstName.metaString("literal"), "Beta", "enum/scalar literal is the raw text");
        assertNull(firstName.metaString("name"), "enum constant name needs the model - null on parse side");
        assertNotNull(firstName.metaNumber("type"));
    }

    /**
     * DSL: plain field, descending, dot path, coalesce.
     */
    @Test
    public void dslBasics() throws Exception {
        final List<SstNode> byAge = new ArrayList<>(items());
        byAge.sort(DslComparator.parse("age"));
        assertEquals(names(byAge), List.of("alpha", "Gamma", "Beta"), "7, 7, 30");

        final List<SstNode> byNameDesc = new ArrayList<>(items());
        byNameDesc.sort(DslComparator.parse("-name"));
        assertEquals(names(byNameDesc), List.of("alpha", "Gamma", "Beta"), "desc by raw name (ASCII: lowercase > uppercase)");

        final List<SstNode> byLower = new ArrayList<>(items());
        byLower.sort(DslComparator.parse("lower(name)"));
        assertEquals(names(byLower), List.of("alpha", "Beta", "Gamma"), "case-insensitive");
        assertEquals(DslComparator.parse("lower(name)").key(), "lower(name)");
    }

    /**
     * DSL: meta segment - sort by the size of the tags array (missing tags = null last).
     */
    @Test
    public void dslMetaSize() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        sorted.sort(DslComparator.parse("tags.@size"));
        assertEquals(names(sorted), List.of("Gamma", "Beta", "alpha"), "tags size 1, 2, null-last");
    }

    /**
     * DSL: fn len() compares text lengths; multi-level spec with fallback chain.
     */
    @Test
    public void dslFnLenAndFallbackChain() throws Exception {
        final List<SstNode> byLen = new ArrayList<>(items());
        byLen.sort(DslComparator.parse("len(name)"));
        assertEquals(names(byLen), List.of("Beta", "alpha", "Gamma"), "lengths 4, 5, 5 - stable");

        final List<SstNode> chained = new ArrayList<>(items());
        final ComparatorSstNode cmp = DslComparator.parse("age, -name");
        chained.sort(cmp);
        assertEquals(names(chained), List.of("alpha", "Gamma", "Beta"), "age 7 tie: -name desc (alpha > Gamma in ASCII); then 30");
        assertEquals(cmp.key(), "age, -name");
    }

    /**
     * DSL: malformed specs throw.
     */
    @Test
    public void dslMalformedThrows() {
        assertThrows(IllegalArgumentException.class, () -> DslComparator.parse(""));
        assertThrows(IllegalArgumentException.class, () -> DslComparator.parse("bogus(name)"));
        assertThrows(IllegalArgumentException.class, () -> DslComparator.parse("-"));
    }
}
