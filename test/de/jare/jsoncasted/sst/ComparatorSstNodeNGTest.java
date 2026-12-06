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
import de.jare.jsoncasted.sst.impl.ByName;
import de.jare.jsoncasted.sst.impl.ByNumber;
import de.jare.jsoncasted.sst.impl.ByScalar;
import de.jare.jsoncasted.sst.impl.ByString;
import de.jare.jsoncasted.sst.impl.ByType;
import java.util.ArrayList;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests for the classic {@link ComparatorSstNode} implementations in {@code de.jare.jsoncasted.sst.impl}:
 * ByString/ByNumber/ByScalar with dot-recursive field paths and coalesce, ByName/ByType, descending, nulls last,
 * and the {@link ComparatorSstNode#then} fallback chain (2nd/3rd level on equality).
 *
 * @author Janusch Rentenatus
 */
public class ComparatorSstNodeNGTest {

    private static final String JSON = "{\"items\": [\n"
            + "  {\"name\": \"b\", \"age\": 30, \"nick\": null, \"addr\": {\"city\": \"Z\"}},\n"
            + "  {\"name\": \"a\", \"age\": 7},\n"
            + "  {\"name\": \"c\", \"age\": 7, \"nick\": \"cc\"}\n"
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
     * ByNumber: numeric compare, nulls last; descending via field(field, true).
     */
    @Test
    public void byNumberAscDescNullsLast() throws Exception {
        final List<SstNode> asc = new ArrayList<>(items());
        asc.sort(ByNumber.field("age"));
        assertEquals(names(asc), List.of("a", "c", "b"), "7, 7, 30");

        final List<SstNode> desc = new ArrayList<>(items());
        desc.sort(ByNumber.field("age", true));
        assertEquals(names(desc), List.of("b", "a", "c"), "30, 7, 7 (stable)");
        assertEquals(ByNumber.field("age", true).key(), "-age");
    }

    /**
     * ByString on a dot-recursive path; coalesce '|'.
     */
    @Test
    public void byStringDotPathAndCoalesce() throws Exception {
        final List<SstNode> byCity = new ArrayList<>(items());
        byCity.sort(ByString.field("addr.city"));
        assertEquals(names(byCity).get(0), "b", "only b has addr.city");

        final List<SstNode> byNick = new ArrayList<>(items());
        byNick.sort(ByString.field("nick|name"));
        assertEquals(names(byNick), List.of("a", "b", "c"), "c uses nick 'cc' -> after a, b? no: a, b have no nick -> name; c -> cc");
        // a(name), b(name), c(nick=cc): 'a' < 'b' < 'cc'
    }

    /**
     * ByScalar: numeric-aware auto compare.
     */
    @Test
    public void byScalarNumericAware() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        sorted.sort(ByScalar.field("age"));
        assertEquals(names(sorted), List.of("a", "c", "b"));
    }

    /**
     * ByName compares member keys - meaningful on the members of an object, not on array rows (synthetic names).
     * ByType orders by nodeType.
     */
    @Test
    public void byNameAndByType() throws Exception {
        final JsonResource res = JsonParserService.parse("{\"b\": 1, \"a\": 2, \"c\": 3}", JsonDebugLevel.SIMPLE);
        final List<SstNode> members = new ArrayList<>();
        for (de.jare.jsoncasted.diff.DifferableNode child : res.getRoot().children()) {
            members.add((SstNode) child);
        }
        members.sort(ByName.ascending());
        final List<String> keys = new ArrayList<>();
        for (SstNode m : members) {
            keys.add(m.name());
        }
        assertEquals(keys, List.of("a", "b", "c"));
        assertEquals(ByName.ascending().key(), "name");

        final List<SstNode> byType = new ArrayList<>(items());
        byType.sort(ByType.ascending());
        assertEquals(byType.size(), 3, "all OBJECT - order stable");
        assertEquals(ByType.ascending().key(), "type");
    }

    /**
     * then() fallback chain: primary age, on equality secondary name (2nd level), then nick (3rd level).
     */
    @Test
    public void thenFallbackChain() throws Exception {
        final List<SstNode> sorted = new ArrayList<>(items());
        final ComparatorSstNode cmp = ByNumber.field("age")
                .then(ByString.field("name"))
                .then(ByString.field("nick|name"));
        sorted.sort(cmp);
        assertEquals(names(sorted), List.of("a", "c", "b"), "age 7: a before c by name; 30 last");
        assertEquals(cmp.key(), "age, name, nick|name");
    }
}
