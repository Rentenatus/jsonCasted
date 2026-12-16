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
 * Model imports (dependent-models.md §4/§5): {@link JsonModel#importPublics(JsonModel)} wires another model as an
 * imported model - its PUBLIC types resolve via {@link JsonModel#getJsonClass(String)} and the descriptor's
 * {@code getType}, PROTECTED types stay internal. The dependency is recorded in the descriptor's {@code imports}
 * list and serialized into description files. Cyclic imports terminate.
 *
 * @author Janusch Rentenatus
 */
public class ModelImportsNGTest {

    private static final String NODE = SharedNode.class.getName();
    private static final String BOX = SharedRefBox.class.getName();
    private static final String OWN = SharedBox.class.getName();

    /**
     * Model A: SharedNode is PUBLIC and exported (the "Tarif"), SharedRefBox is PROTECTED (the internal detail).
     */
    private JsonModel modelA() {
        final JsonModel model = new JsonModel("modelA");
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
     * Model B: own type SharedBox, imports the publics of A.
     */
    private JsonModel modelB(JsonModel a) {
        final JsonModel model = new JsonModel("modelB");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass own = model.newJsonReflect(SharedBox.class);
        own.addField("name", asString);
        model.importPublics(a);
        return model;
    }

    /**
     * The PUBLIC export of A resolves in B - at JsonModel level (shared JsonClass instance) and at descriptor
     * level (getType fallback); the import is recorded in the descriptor's imports list.
     */
    @Test
    public void testPublicExportResolvesInImportingModel() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final JsonClass viaModel = b.getJsonClass(NODE);
        assertNotNull(viaModel, "the PUBLIC class of A must resolve via import fallback");
        assertSame(viaModel, a.getJsonClass(NODE), "the shared instance is returned, not a copy");

        final JsonTypeDescriptor viaDescriptor = b.getOrCreateDescriptor().getType(NODE);
        assertNotNull(viaDescriptor, "the PUBLIC type must resolve via descriptor fallback");
        assertTrue(viaDescriptor.isExternal(), "served as external ghost (dependent-models.md §11)");
        assertFalse(viaDescriptor.isPublic(), "the ghost is not PUBLIC in B - not re-exportable");
        assertTrue(a.getOrCreateDescriptor().getType(NODE).isPublic(), "the REAL type stays PUBLIC in A");

        assertTrue(b.getOrCreateDescriptor().getImports().contains("modelA"),
                "the dependency B->A must be recorded: " + b.getOrCreateDescriptor().getImports());
        assertSame(b.getImportedModels().get(0), a);
    }

    /**
     * The class-based lookup has the same import fallback as the name-based one (review finding F5): the writer
     * and converter services resolve objects via {@code getJsonClass(ob.getClass())}, so an imported PUBLIC
     * instance must be found by its Java class in B as well - PROTECTED types stay invisible.
     */
    @Test
    public void testClassBasedLookupUsesImportFallback() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        assertSame(b.getJsonClass(SharedNode.class), a.getJsonClass(NODE),
                "class-based lookup must resolve the imported PUBLIC type via fallback");
        assertNull(b.getJsonClass(SharedRefBox.class),
                "class-based lookup must not resolve A's PROTECTED type");
    }

    /**
     * PROTECTED types of A stay invisible in B (dependent-models.md §5: only B + A.export are visible).
     */
    @Test
    public void testProtectedTypeStaysInternal() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        assertNull(b.getJsonClass(BOX), "the PROTECTED class of A must not resolve in B");
        assertNull(b.getOrCreateDescriptor().getType(BOX),
                "the PROTECTED type must not resolve via descriptor fallback");
        assertNull(b.getOrCreateDescriptor().getTypePerceptive("SharedRefBox"));
    }

    /**
     * Own types win over imported ones (shadowing): B's own PROTECTED type with the same name is returned first.
     */
    @Test
    public void testOwnTypeShadowsImported() {
        final JsonModel a = modelA();
        final JsonModel b = new JsonModel("modelB");
        b.addBasicModel();
        final JsonClass asString = b.getJsonClass("String");
        final JsonClass ownShadow = b.newJsonReflect(SharedNode.class); // same name, PROTECTED in B
        ownShadow.addField("text", asString);
        b.importPublics(a);

        final JsonTypeDescriptor found = b.getOrCreateDescriptor().getType(NODE);
        assertNotNull(found);
        assertFalse(found.isPublic(), "B's own PROTECTED type shadows the imported PUBLIC one");
        assertSame(b.getJsonClass(NODE), ownShadow);
    }

    /**
     * Cyclic imports (A imports B, B imports A) terminate instead of recursing forever.
     */
    @Test
    public void testCyclicImportsTerminate() {
        final JsonModel a = modelA();
        final JsonModel b = new JsonModel("modelB");
        b.addBasicModel();
        final JsonClass asString = b.getJsonClass("String");
        final JsonClass own = b.newJsonReflect(SharedBox.class); // B's own type, PUBLIC this time
        own.addField("name", asString);
        own.asPublic(); // before the descriptor is built: visibility is snapshotted into the descriptor
        b.importPublics(a);
        a.importPublics(b); // close the cycle

        assertNotNull(b.getOrCreateDescriptor().getType(NODE), "the cycle must terminate");
        assertNotNull(a.getOrCreateDescriptor().getType(OWN),
                "A resolves B's PUBLIC type through the cycle");
        assertNull(b.getOrCreateDescriptor().getType(BOX),
                "A's PROTECTED type stays invisible to B even through the cycle");
    }

    /**
     * The imports list is serialized into the description file and loads back; the runtime wiring is re-attached
     * afterwards and resolution works again.
     */
    @Test
    public void testImportsSurviveDescriptionFileRoundTrip() throws Exception {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final Path file = Files.createTempFile("modelB", ".json");
        try {
            b.getOrCreateDescriptor().saveAs(file.toString());
            final String json = Files.readString(file);
            assertTrue(json.contains("\"imports\""), "the imports field must be written: " + json);
            assertTrue(json.contains("modelA"));

            final JsonModelDescriptorDefinition metaDef = JsonModelDescriptorDefinition.getInstance();
            final JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
            final WoodResolution reso = JsonParser.parse(resource, metaDef.getDescriptor(),
                    metaDef.getRootClass().getcName());
            final JsonModelDescriptor loaded = (JsonModelDescriptor) JsonBuilder
                    .buildInstance(metaDef.getModel(), true, reso.getAnswer());

            assertEquals(loaded.getImports(), java.util.List.of("modelA"),
                    "the imports list must load back");
            assertNull(loaded.getType(NODE),
                    "without runtime wiring the imported type does not resolve after a file load");

            loaded.addImportedModel("modelA", a.getOrCreateDescriptor());
            assertNotNull(loaded.getType(NODE), "after re-wiring, the PUBLIC import resolves again");
        } finally {
            Files.deleteIfExists(file);
        }
    }

}
