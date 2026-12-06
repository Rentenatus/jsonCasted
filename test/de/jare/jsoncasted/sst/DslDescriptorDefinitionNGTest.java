/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParseException;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.JsonWriteException;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonNode;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;
import de.jare.jsoncasted.sst.dsl.DslComparatorList;
import de.jare.jsoncasted.sst.dsl.def.DslDescriptorDefinition;
import de.jare.jsoncasted.validation.core.ValidationResult;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the comparator registry file format (sstnode-konzept.md): {@link DslDescriptorDefinition} parses a
 * {@link DslComparatorList} JSON, the entries stay plain data (name + unparsed spec), and {@link DslComparatorDef#toComparator()}
 * substitutes params and parses the spec only on use.
 *
 * @author Janusch Rentenatus
 */
public class DslDescriptorDefinitionNGTest {

    private static final String REGISTRY_JSON = """
            {
              "_class": "de.jare.jsoncasted.sst.dsl.DslComparatorList",
              "comparators": [
                { "_class": "de.jare.jsoncasted.sst.dsl.DslComparatorDef", "name": "byAge", "spec": "age" },
                { "_class": "de.jare.jsoncasted.sst.dsl.DslComparatorDef", "name": "byNameLower",
                  "spec": "lower(${0})", "params": ["name"] },
                { "_class": "de.jare.jsoncasted.sst.dsl.DslComparatorDef", "name": "byAgeThenName",
                  "spec": "age, -lower(name)" }
              ]
            }
            """;

    private static DslComparatorList parseRegistry(String json) throws JsonParseException, IOException, de.jare.jsoncasted.model.JsonBuildException {
        final DslDescriptorDefinition definition = DslDescriptorDefinition.getInstance();
        final JsonResource res = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution resolution = JsonParser.parse(res, definition.getDescriptor(),
                definition.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final Object build = JsonBuilder.buildInstance(definition.getModel(), false, resolution.getAnswer());
        return (DslComparatorList) build;
    }

    /**
     * The definition itself must be a valid model.
     */
    @Test
    public void testDefinitionValidates() {
        final ValidationResult result = DslDescriptorDefinition.getInstance().validateDefinition();
        assertFalse(result.hasErrors(), result.prettyPrint());
    }

    /**
     * A registry file parses into DslComparatorDef entries; name and spec arrive as plain data.
     */
    @Test
    public void testRegistryParsesAsPlainData() throws Exception {
        final DslComparatorList list = parseRegistry(REGISTRY_JSON);
        assertNotNull(list);
        assertEquals(list.getComparators().size(), 3);
        final DslComparatorDef byAge = list.find("byAge");
        assertNotNull(byAge);
        assertEquals(byAge.getName(), "byAge");
        assertEquals(byAge.getSpec(), "age", "the spec stays unparsed data");
        assertTrue(byAge.getParams().isEmpty());
        assertNull(list.find("nope"));
    }

    /**
     * toComparator() parses the spec on use and sorts real nodes; a bad spec throws only here, not at parse time.
     */
    @Test
    public void testToComparatorParsesSpecOnUse() throws Exception {
        final DslComparatorList list = parseRegistry(REGISTRY_JSON);
        final ComparatorSstNode byAge = list.find("byAge").toComparator();
        assertEquals(byAge.key(), "age");

        final List<SstNode> rows = new ArrayList<>();
        rows.add(JsonNode.objectNode().put("age", JsonNode.numberNode(30)).put("name", JsonNode.stringNode("Bob")));
        rows.add(JsonNode.objectNode().put("age", JsonNode.numberNode(20)).put("name", JsonNode.stringNode("alice")));
        rows.sort(byAge);
        assertEquals(rows.get(0).child("age").asNumber(), 20.0, "ascending by age");
    }

    /**
     * ${i} placeholders are substituted from params before parsing: "lower(${0})" with param "name" sorts by
     * lower(name).
     */
    @Test
    public void testParamSubstitution() throws Exception {
        final DslComparatorList list = parseRegistry(REGISTRY_JSON);
        final DslComparatorDef def = list.find("byNameLower");
        assertEquals(def.getParams(), List.of("name"));
        final ComparatorSstNode comp = def.toComparator();
        assertEquals(comp.key(), "lower(name)");

        final List<SstNode> rows = new ArrayList<>();
        rows.add(JsonNode.objectNode().put("name", JsonNode.stringNode("Zulu")));
        rows.add(JsonNode.objectNode().put("name", JsonNode.stringNode("alpha")));
        rows.sort(comp);
        assertEquals(rows.get(0).child("name").asText(), "alpha", "lower(name) ascending");
    }

    /**
     * Multi level spec chains via then(): "age, -lower(name)" falls back to descending name on equal age.
     */
    @Test
    public void testThenFallbackChain() throws Exception {
        final DslComparatorList list = parseRegistry(REGISTRY_JSON);
        final ComparatorSstNode comp = list.find("byAgeThenName").toComparator();
        final List<SstNode> rows = new ArrayList<>();
        rows.add(JsonNode.objectNode().put("age", JsonNode.numberNode(20)).put("name", JsonNode.stringNode("Bob")));
        rows.add(JsonNode.objectNode().put("age", JsonNode.numberNode(20)).put("name", JsonNode.stringNode("alice")));
        rows.add(JsonNode.objectNode().put("age", JsonNode.numberNode(10)).put("name", JsonNode.stringNode("X")));
        rows.sort(comp);
        assertEquals(rows.get(0).child("age").asNumber(), 10.0);
        assertEquals(rows.get(1).child("name").asText(), "Bob", "equal age: -lower(name) desc -> Bob before alice");
        assertEquals(rows.get(2).child("name").asText(), "alice");
    }

    /**
     * Roundtrip: a parsed registry writes back to JSON and reparses to the same declarations.
     */
    @Test
    public void testRegistryRoundtrip() throws Exception {
        final DslDescriptorDefinition definition = DslDescriptorDefinition.getInstance();
        final DslComparatorList list = parseRegistry(REGISTRY_JSON);
        final String written = JsonObjectWriter.writeToString(list, definition, definition.getRootClass());
        final DslComparatorList reloaded = parseRegistry(written);
        assertEquals(reloaded.getComparators().size(), 3);
        assertEquals(reloaded.find("byNameLower").getSpec(), "lower(${0})");
        assertEquals(reloaded.find("byNameLower").getParams(), List.of("name"));
        assertEquals(reloaded.find("byAgeThenName").getSpec(), "age, -lower(name)");
    }

    /**
     * A malformed spec is stored as data without complaint and only fails when the comparator is built.
     */
    @Test
    public void testBadSpecFailsOnlyOnUse() throws Exception {
        final DslComparatorList list = parseRegistry("""
                {
                  "_class": "de.jare.jsoncasted.sst.dsl.DslComparatorList",
                  "comparators": [
                    { "_class": "de.jare.jsoncasted.sst.dsl.DslComparatorDef", "name": "bad", "spec": "bogus(!!)" }
                  ]
                }
                """);
        assertEquals(list.find("bad").getSpec(), "bogus(!!)", "stored verbatim, no parse at load");
        assertThrows(IllegalArgumentException.class, () -> list.find("bad").toComparator());
    }
}
