/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.jsoncasted.io.writer;

import de.jare.debug.JsonDebugLevel;
import de.jare.impltest.lib.SharedNode;
import de.jare.impltest.lib.SharedRefBox;
import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.JsonWoodIdLevel;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.JsonTypeVisibility;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonClass;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * PUBLIC visibility and the wood id at birth (dependent-models.md §3/§6): the default visibility is PROTECTED,
 * only an explicit {@code asPublic()} makes a type exportable/referenceable, and an instance of a PUBLIC type
 * carries its {@code _woodObjectId} from birth - the writer emits the member even for inline containment children.
 * The descriptor level carries the visibility so the editor (jce/wjj) sees it: only an explicit PUBLIC is written
 * into description files, the PROTECTED default stays absent.
 *
 * @author Janusch Rentenatus
 */
public class PublicTypeWoodIdNGTest {

    /**
     * The default visibility of a freshly built class is PROTECTED (dependent-models.md §3); only asPublic()
     * flips it to PUBLIC.
     */
    @Test
    public void testDefaultVisibilityIsProtected() {
        final JsonModel model = new JsonModel("visDefault");
        model.addBasicModel();
        final JsonClass node = model.newJsonReflect(SharedNode.class);
        assertEquals(node.getVisibility(), JsonTypeVisibility.PROTECTED,
                "the default must be PROTECTED, not PUBLIC");
        node.asPublic();
        assertEquals(node.getVisibility(), JsonTypeVisibility.PUBLIC);
        node.asProtected();
        assertEquals(node.getVisibility(), JsonTypeVisibility.PROTECTED);
    }

    /**
     * The export set (first test of it, dependent-models.md §9): without an explicit asPublic() nothing is
     * exported; addExport marks the type PUBLIC and adds it; addExportFrom transfers only PUBLIC types that are
     * in the other model's export set.
     */
    @Test
    public void testExportSetOnlyContainsExplicitPublic() {
        final JsonModel modelA = new JsonModel("visA");
        modelA.addBasicModel();
        final JsonClass tarif = modelA.newJsonReflect(SharedNode.class);
        final JsonClass holder = modelA.newJsonReflect(SharedRefBox.class);

        modelA.addAllPublicClasses();
        assertTrue(modelA.getExportSet().isEmpty(),
                "with the PROTECTED default, addAllPublicClasses must export nothing");

        tarif.asPublic();
        modelA.addExport(tarif.getcName());
        assertTrue(modelA.getExportSet().contains(tarif.getcName()));
        assertFalse(modelA.getExportSet().contains(holder.getcName()),
                "the PROTECTED holder must not be exported");

        final JsonModel modelB = new JsonModel("visB");
        modelB.addBasicModel();
        modelB.addExportFrom(modelA);
        assertTrue(modelB.getExportSet().contains(tarif.getcName()),
                "addExportFrom must import the PUBLIC export of A");
        assertFalse(modelB.getExportSet().contains(holder.getcName()));
    }

    /**
     * ID at birth on the writer side: a containment (owned) child of a PUBLIC type is written inline AND carries
     * its _woodObjectId member - the root plus the child give two members at NECESSARY level.
     */
    @Test
    public void testPublicContainmentChildGetsWoodIdAtWrite() throws Exception {
        final SharedNode node = new SharedNode("core");
        final SharedRefBox box = boxOf(node);
        final String json = write(box, JsonWoodIdLevel.NECESSARY, true);
        assertEquals(countOccurrences(json, "_woodObjectId"), 2,
                "root + PUBLIC child both carry an id: " + json);
        assertTrue(json.matches("(?s).*\"text\": \"core\".*"), "the child content must be written: " + json);
    }

    /**
     * Control case: with the PROTECTED default the containment child is written inline WITHOUT an id - only the
     * root carries one. This is the EMF containment behaviour (dependent-models.md §7).
     */
    @Test
    public void testProtectedContainmentChildGetsNoId() throws Exception {
        final SharedNode node = new SharedNode("core");
        final SharedRefBox box = boxOf(node);
        final String json = write(box, JsonWoodIdLevel.NECESSARY, false);
        assertEquals(countOccurrences(json, "_woodObjectId"), 1,
                "only the root carries an id, the PROTECTED child stays inline without one: " + json);
    }

    /**
     * INLINE is the explicit no-identity write mode (e.g. API payloads): even a PUBLIC child is cloned inline
     * without any _woodObjectId.
     */
    @Test
    public void testInlineWritesNoIdEvenForPublic() throws Exception {
        final SharedNode node = new SharedNode("core");
        final SharedRefBox box = boxOf(node);
        final String json = write(box, JsonWoodIdLevel.INLINE, true);
        assertFalse(json.contains("_woodObjectId"),
                "INLINE must not write any id, not even for PUBLIC types: " + json);
    }

    /**
     * PREFIXED moves the identity of a PUBLIC containment child into the angle bracket prefix in front of the
     * inline object - no _woodObjectId member anywhere.
     */
    @Test
    public void testPrefixedPutsPrefixOnPublicContainmentChild() throws Exception {
        final SharedNode node = new SharedNode("core");
        final SharedRefBox box = boxOf(node);
        final String json = write(box, JsonWoodIdLevel.PREFIXED, true);
        assertFalse(json.contains("_woodObjectId"), "PREFIXED must not write the member form: " + json);
        assertTrue(json.matches("(?s).*<\"\\d+\">\\s*\\{[^}]*\"text\": \"core\".*"),
                "the PUBLIC child must carry the id prefix in front of its inline object: " + json);
    }

    /**
     * The descriptor level carries the visibility (propagation via describeHead): an explicit PUBLIC is visible on
     * the JsonTypeDescriptor, the PROTECTED default stays null.
     */
    @Test
    public void testDescriptorPropagatesVisibility() {
        final JsonModel model = containmentModel(true);
        final JsonModelDescriptor descriptor = model.getOrCreateDescriptor();
        final JsonTypeDescriptor nodeType = descriptor.getType(SharedNode.class.getName());
        assertNotNull(nodeType);
        assertEquals(nodeType.getVisibility(), JsonTypeVisibility.PUBLIC,
                "the PUBLIC class must propagate to its descriptor");
        assertTrue(nodeType.isPublic());
        final JsonTypeDescriptor holderType = descriptor.getType(SharedRefBox.class.getName());
        assertNotNull(holderType);
        assertNull(holderType.getVisibility(), "the PROTECTED default stays null on the descriptor");
        assertFalse(holderType.isPublic());
    }

    /**
     * Description file round trip: only the explicit PUBLIC is written as "visibility": "PUBLIC"; the PROTECTED
     * type entry carries no visibility field at all, and loading the file restores the same values.
     */
    @Test
    public void testModelJsonRoundTripKeepsVisibility() throws Exception {
        final JsonModel model = containmentModel(true);
        final JsonModelDescriptor descriptor = model.getOrCreateDescriptor();

        final JsonModelDescriptorDefinition metaDef = JsonModelDescriptorDefinition.getInstance();
        final String json = JsonObjectWriter.writeToString(descriptor, metaDef,
                metaDef.getDescriptModel());
        assertTrue(json.contains("\"visibility\": \"PUBLIC\""),
                "the PUBLIC type must be written explicitly: " + json);
        assertFalse(json.contains("PROTECTED"),
                "the PROTECTED default must not be written: " + json);

        final JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution reso = JsonParser.parse(resource, metaDef.getDescriptor(),
                metaDef.getRootClass().getcName());
        final JsonModelDescriptor loaded = (JsonModelDescriptor) JsonBuilder
                .buildInstance(metaDef.getModel(), true, reso.getAnswer());
        assertEquals(loaded.getType(SharedNode.class.getName()).getVisibility(), JsonTypeVisibility.PUBLIC,
                "the PUBLIC visibility must survive the file round trip");
        assertNull(loaded.getType(SharedRefBox.class.getName()).getVisibility(),
                "the PROTECTED default must load as null");
    }

    private static int countOccurrences(String haystack, String needle) {
        int count = 0;
        for (int idx = haystack.indexOf(needle); idx >= 0; idx = haystack.indexOf(needle, idx + needle.length())) {
            count++;
        }
        return count;
    }

    private SharedRefBox boxOf(SharedNode node) {
        final SharedRefBox box = new SharedRefBox();
        box.setLeft(node);
        return box;
    }

    /**
     * Builds a model where SharedRefBox holds SharedNode as a plain containment (owned) field "left" - the child
     * is written inline, so its id can only come from the PUBLIC rule.
     */
    private JsonModel containmentModel(boolean nodePublic) {
        final JsonModel model = new JsonModel("publicWoodId");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass node = model.newJsonReflect(SharedNode.class);
        node.addField("text", asString);
        if (nodePublic) {
            node.asPublic();
        }
        final JsonClass holder = model.newJsonReflect(SharedRefBox.class);
        holder.addField("left", node); // default: containment/owned
        model.setRootNodeCast(holder.getcName());
        return model;
    }

    private String write(SharedRefBox box, JsonWoodIdLevel level, boolean nodePublic) throws Exception {
        final JsonModel model = containmentModel(nodePublic);
        final JsonItemDefinition definition = new JsonItemDefinition() {
            @Override
            public JsonModel getModel() {
                return model;
            }

            @Override
            public JsonCastingLevel getCastingLevel() {
                return JsonCastingLevel.NECESSARY_CLASS_DEF;
            }

            @Override
            public JsonWoodIdLevel getWoodIdLevel() {
                return level;
            }
        };
        return JsonObjectWriter.writeToString(box, definition, definition.getRootClass());
    }

}
