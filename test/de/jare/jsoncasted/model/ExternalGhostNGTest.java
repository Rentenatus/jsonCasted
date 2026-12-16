/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.jsoncasted.model;

import de.jare.debug.JsonDebugLevel;
import de.jare.impltest.lib.SharedBox;
import de.jare.impltest.lib.SharedNode;
import de.jare.impltest.lib.SharedRefBox;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonClass;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * External ghost types (dependent-models.md §11): a PUBLIC type resolved through a model import is served as an
 * external ghost - structure visible, marked external, never copied into the importing model's describedTypes and
 * never buildable (the builder refuses it; the type must be linked). The ghost is cached per modelRef::typeName.
 *
 * @author Janusch Rentenatus
 */
public class ExternalGhostNGTest {

    private static final String NODE = SharedNode.class.getName();
    private static final String BOX = SharedRefBox.class.getName();
    private static final String OWN = SharedBox.class.getName();

    /** Model A: SharedNode is PUBLIC and exported, SharedRefBox is PROTECTED. */
    private JsonModel modelA() {
        final JsonModel model = new JsonModel("ghostA");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass tarif = model.newJsonReflect(SharedNode.class);
        tarif.addField("text", asString);
        tarif.asPublic();
        final JsonClass internal = model.newJsonReflect(SharedRefBox.class);
        internal.addField("left", tarif);
        return model;
    }

    /**
     * Model B with a field of the imported type: the field references Tarif by name, and the descriptor build must
     * NOT copy Tarif (or its dependencies) into B's own describedTypes.
     */
    private JsonModel modelB(JsonModel a) {
        final JsonModel model = new JsonModel("ghostB");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass own = model.newJsonReflect(SharedBox.class);
        own.addField("left", asString, de.jare.jsoncasted.model.JsonCollectionType.LIST); // real SharedBox field
        own.addField("tarif", a.getJsonClass(NODE)); // imported shared class, reference by name
        model.setRootNodeCast(own.getcName());
        model.importPublics(a);
        return model;
    }

    /**
     * The import fallback serves an external ghost: PUBLIC, external, structure (fields) visible, cached identity,
     * and NOT registered as an own described type.
     */
    @Test
    public void testImportFallbackServesExternalGhost() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        final JsonModelDescriptor desc = b.getOrCreateDescriptor();

        final JsonTypeDescriptor ghost = desc.getType(NODE);
        assertNotNull(ghost, "the PUBLIC import must resolve");
        assertTrue(ghost.isExternal(), "an imported type is an external ghost");
        assertFalse(ghost.isPublic(),
                "the ghost must NOT be PUBLIC in B - otherwise it could be re-exported and would trigger the PUBLIC rules (birth id, validator)");
        assertEquals(ghost.getFields().size(), 1, "the ghost keeps the field structure visible");
        assertSame(desc.getType(NODE), ghost, "the ghost is cached - same instance on repeat");
        assertFalse(desc.getTypeNames().contains(NODE),
                "the ghost must not leak into B's own describedTypes");
        assertFalse(desc.isDescribed(NODE));
    }

    /**
     * Declaring a field of the imported type must not copy the imported type (or its transitive dependencies)
     * into B's descriptor - the no-copy rule of describeDependencies.
     */
    @Test
    public void testDescribeDependenciesDoesNotCopyImportedTypes() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        final JsonModelDescriptor desc = b.getOrCreateDescriptor();

        assertTrue(desc.getTypeNames().contains(OWN), "B's own type is described");
        assertFalse(desc.getTypeNames().contains(NODE), "Tarif is not copied into B");
        assertFalse(desc.getTypeNames().contains(BOX), "A's PROTECTED dependency is not copied either");
        // but the field still resolves by name via the fallback:
        assertNotNull(desc.getType(NODE));
        assertNull(desc.getType(BOX), "PROTECTED types of A stay invisible in B");
    }

    /**
     * The builder refuses to build an external type inline (dependent-models.md §5/§11): B must link, not build.
     */
    @Test
    public void testBuilderRefusesExternalType() throws Exception {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final String json = "{\n"
                + "  \"left\": [\"a\"],\n"
                + "  \"tarif\": { \"text\": \"inline\" }\n"
                + "}\n";
        final JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution reso = JsonParser.parse(resource, b.getOrCreateDescriptor(),
                b.getRootNodeCast());

        try {
            JsonBuilder.buildInstance(b, true, reso.getAnswer());
            fail("building an external type inline must be refused");
        } catch (JsonBuildException ex) {
            assertTrue(ex.getMessage().contains("must be linked, not built"),
                    "the build exception must name the rule: " + ex.getMessage());
            assertTrue(ex.getMessage().contains(NODE));
        }
    }

    /**
     * Building an external type is ALWAYS an error - even in lenient mode (throwClassEx=false), where other build
     * problems are only logged. A silent null would punch an invisible hole into the object graph.
     */
    @Test
    public void testBuilderRefusesExternalTypeEvenInLenientMode() throws Exception {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final String json = "{\n"
                + "  \"left\": [\"a\"],\n"
                + "  \"tarif\": { \"text\": \"inline\" }\n"
                + "}\n";
        final JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution reso = JsonParser.parse(resource, b.getOrCreateDescriptor(),
                b.getRootNodeCast());

        try {
            JsonBuilder.buildInstance(b, false, reso.getAnswer());
            fail("building an external type must be an error even with throwClassEx=false");
        } catch (JsonBuildException ex) {
            assertTrue(ex.getMessage().contains("must be linked, not built"),
                    "the build exception must name the rule: " + ex.getMessage());
        }
    }

    /**
     * Re-export protection (dependent-models.md §11): the ghost is not PUBLIC in B, so it is not re-exportable
     * (the export set is removed; PUBLIC alone is the rule, and the ghost is not PUBLIC); a transitive import
     * (C imports B, B imports A) still resolves the type as an external ghost through the chain.
     */
    @Test
    public void testGhostIsNotReExportableButTransitivelyImportable() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        final JsonTypeDescriptor ghostInB = b.getOrCreateDescriptor().getType(NODE);
        assertTrue(ghostInB.isExternal());
        assertFalse(ghostInB.isPublic(), "the ghost is not PUBLIC in B - not re-exportable");
        assertFalse(b.getOrCreateDescriptor().getTypeNames().contains(NODE),
                "and not an own type of B either");

        final JsonModel c = new JsonModel("ghostC");
        c.addBasicModel();
        c.importPublics(b);
        final JsonTypeDescriptor viaC = c.getOrCreateDescriptor().getType(NODE);
        assertNotNull(viaC, "transitive import C->B->A must resolve the type");
        assertTrue(viaC.isExternal(), "still an external ghost in C");
        assertFalse(viaC.isPublic(), "and still not re-exportable from C");
    }

    /**
     * The external flag itself serializes into description files when set on an own type entry (e.g. hand-edited),
     * and loads back; own types without the flag stay clean.
     */
    @Test
    public void testExternalFlagRoundTrip() throws Exception {
        final JsonModelDescriptor desc = new JsonModelDescriptor("ghostRoundTrip");
        desc.addType(new JsonTypeDescriptor(NODE).withExternal(Boolean.TRUE));
        desc.addType(new JsonTypeDescriptor(OWN));

        final Path file = Files.createTempFile("ghost", ".json");
        try {
            desc.saveAs(file.toString());
            final String json = Files.readString(file);
            assertTrue(json.contains("\"external\": true"), "the external flag must be written: " + json);

            final JsonModelDescriptorDefinition metaDef = JsonModelDescriptorDefinition.getInstance();
            final JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
            final WoodResolution reso = JsonParser.parse(resource, metaDef.getDescriptor(),
                    metaDef.getRootClass().getcName());
            final JsonModelDescriptor loaded = (JsonModelDescriptor) JsonBuilder
                    .buildInstance(metaDef.getModel(), true, reso.getAnswer());

            assertTrue(loaded.getType(NODE).isExternal(), "external loads back as TRUE");
            assertFalse(loaded.getType(OWN).isExternal(), "own types stay non-external");
        } finally {
            Files.deleteIfExists(file);
        }
    }

}
