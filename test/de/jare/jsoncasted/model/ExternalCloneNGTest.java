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
import de.jare.jsoncasted.item.builder.BuilderService;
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
 * Clone-at-Import, guard side (dependent-models.md §11): types cloned from an imported model carry
 * origin EXTERNAL / DEEP_EXTERNAL and are NEVER built by the importing model - the builder refuses them with a hard
 * error (even in lenient mode). The origin serializes into description files and loads back.
 *
 * @author Janusch Rentenatus
 */
public class ExternalCloneNGTest {

    private static final String NODE = SharedNode.class.getName();
    private static final String BOX = SharedRefBox.class.getName();
    private static final String OWN = SharedBox.class.getName();

    /** Model A: SharedRefBox PUBLIC (the export), its field type SharedNode PROTECTED (closure). */
    private JsonModel modelA() {
        final JsonModel model = new JsonModel("cloneA");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass base = model.newJsonReflect(SharedNode.class);
        base.addField("text", asString);
        final JsonClass tarif = model.newJsonReflect(SharedRefBox.class);
        tarif.addField("left", base);
        tarif.asPublic();
        return model;
    }

    /** Model B: own SharedBox with a field of the imported type, then importPublics(A). */
    private JsonModel modelB(JsonModel a) {
        final JsonModel model = new JsonModel("cloneB");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass own = model.newJsonReflect(SharedBox.class);
        own.addField("left", asString, JsonCollectionType.LIST);
        model.setRootNodeCast(own.getcName());
        model.importPublics(a, ImportMode.FULL);
        return model;
    }

    /**
     * The builder refuses to build an EXTERNAL clone - hard error (throwClassEx=true). The guard sits on the
     * descriptor's origin, so it fires wherever buildObject gets the clone as context type.
     */
    @Test
    public void testBuilderRefusesExternalClone() throws Exception {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        final JsonTypeDescriptor clone = b.getOrCreateDescriptor().getType(BOX);
        assertEquals(clone.getOrigin(), JsonTypeOrigin.EXTERNAL);

        final JsonResource resource = JsonParserService.parse("{\"left\": {\"text\": \"x\"}}", JsonDebugLevel.SIMPLE);
        final WoodResolution reso = JsonParser.parse(resource, b.getOrCreateDescriptor(), b.getRootNodeCast());

        final BuilderService svc = new BuilderService(b, true);
        try {
            svc.buildObject(reso.getAnswer(), clone);
            fail("building an external clone must be refused");
        } catch (JsonBuildException ex) {
            assertTrue(ex.getMessage().contains("must be linked, not built"),
                    "the build exception must name the rule: " + ex.getMessage());
        }
    }

    /**
     * Same refusal in lenient mode (throwClassEx=false): a silent null would punch an invisible hole into the graph.
     */
    @Test
    public void testBuilderRefusesExternalCloneEvenInLenientMode() throws Exception {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        final JsonTypeDescriptor clone = b.getOrCreateDescriptor().getType(BOX);

        final JsonResource resource = JsonParserService.parse("{\"left\": {\"text\": \"x\"}}", JsonDebugLevel.SIMPLE);
        final WoodResolution reso = JsonParser.parse(resource, b.getOrCreateDescriptor(), b.getRootNodeCast());

        final BuilderService svc = new BuilderService(b, false);
        try {
            svc.buildObject(reso.getAnswer(), clone);
            fail("building an external clone must be an error even with throwClassEx=false");
        } catch (JsonBuildException ex) {
            assertTrue(ex.getMessage().contains("must be linked, not built"));
        }
    }

    /**
     * The origin key serializes into the description file and loads back; OWN stays absent.
     */
    @Test
    public void testOriginRoundTrip() throws Exception {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final Path file = Files.createTempFile("clone", ".json");
        try {
            b.getOrCreateDescriptor().saveAs(file.toString());
            final String json = Files.readString(file);
            assertTrue(json.contains("\"origin\": \"EXTERNAL\""), "EXTERNAL is written: " + json);
            assertTrue(json.contains("\"origin\": \"DEEP_EXTERNAL\""), "DEEP_EXTERNAL is written: " + json);

            final JsonModelDescriptorDefinition metaDef = JsonModelDescriptorDefinition.getInstance();
            final JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
            final WoodResolution reso = JsonParser.parse(resource, metaDef.getDescriptor(),
                    metaDef.getRootClass().getcName());
            final JsonModelDescriptor loaded = (JsonModelDescriptor) JsonBuilder
                    .buildInstance(metaDef.getModel(), true, reso.getAnswer());
            loaded.normalizeRepoTree(); // package-tree.md step 2: merge rootRepo tree into the flat map after load

            assertEquals(loaded.getType(BOX).getOrigin(), JsonTypeOrigin.EXTERNAL);
            assertTrue(loaded.getType(BOX).isExternal());
            assertEquals(loaded.getType(NODE).getOrigin(), JsonTypeOrigin.DEEP_EXTERNAL);
            assertNull(loaded.getType(OWN).getOrigin(), "own types stay OWN (null, not written)");
        } finally {
            Files.deleteIfExists(file);
        }
    }

}
