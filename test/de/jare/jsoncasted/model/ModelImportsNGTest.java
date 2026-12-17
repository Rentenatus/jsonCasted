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
 * Clone-at-Import (dependent-models.md §11): {@link JsonModel#importPublics(JsonModel)} deep-clones the other
 * model's own PUBLIC types plus the transitive closure of their field types into this descriptor. Clones of PUBLIC
 * types get origin EXTERNAL, closure types that were PROTECTED get DEEP_EXTERNAL. After the import the importing
 * descriptor is self-contained - the other model is not needed at runtime, nothing is wired at load.
 *
 * @author Janusch Rentenatus
 */
public class ModelImportsNGTest {

    private static final String NODE = SharedNode.class.getName();
    private static final String BOX = SharedRefBox.class.getName();
    private static final String OWN = SharedBox.class.getName();

    /**
     * Model A: SharedRefBox is PUBLIC and exported (the "Tarif"), its field type SharedNode is PROTECTED
     * (the "Basistein" - comes along as DEEP_EXTERNAL). SharedBox stays PROTECTED and unreferenced.
     */
    private JsonModel modelA() {
        final JsonModel model = new JsonModel("modelA");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass base = model.newJsonReflect(SharedNode.class);
        base.addField("text", asString); // PROTECTED internal detail
        final JsonClass tarif = model.newJsonReflect(SharedRefBox.class);
        tarif.addField("left", base);
        tarif.addField("right", base);
        tarif.asPublic();
        model.newJsonReflect(SharedBox.class); // PROTECTED, unreferenced by any export
        return model;
    }

    /** Model B: own type SharedBox, imports the publics of A. */
    private JsonModel modelB(JsonModel a) {
        final JsonModel model = new JsonModel("modelB");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass own = model.newJsonReflect(SharedBox.class);
        own.addField("left", asString, JsonCollectionType.LIST);
        model.setRootNodeCast(own.getcName());
        model.importPublics(a, ImportMode.FULL);
        return model;
    }

    /**
     * Clone-at-Import: the PUBLIC export of A is cloned into B's describedTypes as EXTERNAL (deep, not the same
     * instance), the dependency is recorded in imports.
     */
    @Test
    public void testPublicExportIsClonedAsExternal() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        final JsonModelDescriptor desc = b.getOrCreateDescriptor();

        final JsonTypeDescriptor clone = desc.getType(BOX);
        assertNotNull(clone, "the PUBLIC export must be cloned into B");
        assertEquals(clone.getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertTrue(clone.isExternal());
        assertFalse(clone.isPublic(), "Klon-Regel 1: Origin ueberbügelt Visibility - ein EXTERNAL-Klon ist nie PUBLIC (B kapselt A)");
        assertEquals(clone.getFields().size(), 2, "field structure is cloned");
        assertNotSame(clone, a.getOrCreateDescriptor().getType(BOX), "it is a deep clone, not the shared instance");
        assertNotSame(clone.getFields().get(0), a.getOrCreateDescriptor().getType(BOX).getFields().get(0));

        assertTrue(desc.getImports().contains("modelA"), "the dependency B->A is recorded: " + desc.getImports());
    }

    /**
     * Transitive closure: the PROTECTED field type of the export (SharedNode) is cloned along as DEEP_EXTERNAL.
     * The unreferenced PROTECTED type of A (SharedBox... wait, OWN is B's own) stays out.
     */
    @Test
    public void testClosureTypeIsDeepExternal() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        final JsonModelDescriptor desc = b.getOrCreateDescriptor();

        final JsonTypeDescriptor deep = desc.getType(NODE);
        assertNotNull(deep, "the PROTECTED field type of the export comes along in the closure");
        assertEquals(deep.getOrigin(), JsonTypeOrigin.DEEP_EXTERNAL);
        assertFalse(deep.isPublic());

        // a PROTECTED type of A that no export references is NOT cloned:
        // assert by count - exactly the export (BOX) and its closure (NODE) were cloned
        long externals = desc.getTypeNames().stream()
                .map(desc::getType)
                .filter(t -> JsonTypeOrigin.isExternal(t.getOrigin()))
                .count();
        assertEquals(externals, 2, "exactly the export and its closure are cloned: " + desc.getTypeNames());
    }

    /**
     * Own types shadow the import (no overwrite) and stay OWN.
     */
    @Test
    public void testOwnTypeShadowsImport() {
        final JsonModel a = modelA();
        final JsonModel b = new JsonModel("modelB");
        b.addBasicModel();
        final JsonClass asString = b.getJsonClass("String");
        final JsonClass ownShadow = b.newJsonReflect(SharedRefBox.class); // same name as A's export, OWN
        ownShadow.addField("left", asString);
        b.importPublics(a, ImportMode.FULL);

        final JsonTypeDescriptor found = b.getOrCreateDescriptor().getType(BOX);
        assertNotNull(found);
        assertNull(found.getOrigin(), "B's own type stays OWN and shadows the import");
        assertEquals(found.getFields().size(), 1, "B's own definition wins, not the clone");
    }

    /**
     * No re-export: C imports B, but only B's OWN PUBLIC types are cloned - A's clone in B is not re-exported.
     */
    @Test
    public void testClonesAreNotReExported() {
        final JsonModel a = modelA();
        // B exports its OWN type - asPublic BEFORE the descriptor is built (visibility is snapshotted at build)
        final JsonModel b = new JsonModel("modelB");
        b.addBasicModel();
        final JsonClass asString = b.getJsonClass("String");
        final JsonClass own = b.newJsonReflect(SharedBox.class);
        own.addField("left", asString, JsonCollectionType.LIST);
        own.asPublic();
        b.importPublics(a, ImportMode.FULL);

        final JsonModel c = new JsonModel("modelC");
        c.addBasicModel();
        c.importPublics(b, ImportMode.FULL);
        final JsonModelDescriptor descC = c.getOrCreateDescriptor();

        assertNotNull(descC.getType(OWN), "B's own PUBLIC type is imported into C");
        assertEquals(descC.getType(OWN).getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertNull(descC.getType(BOX), "A's EXTERNAL clone in B is not re-exported to C");
        assertNull(descC.getType(NODE));
    }

    /**
     * Self-contained: B's description file contains the clones (origin serialized) and the imports list, and
     * loads back WITHOUT any runtime wiring - no other model needed.
     */
    @Test
    public void testClonesSurviveDescriptionFileRoundTrip() throws Exception {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final Path file = Files.createTempFile("modelB", ".json");
        try {
            b.getOrCreateDescriptor().saveAs(file.toString());
            final String json = Files.readString(file);
            assertTrue(json.contains("\"imports\""), "imports provenance is written: " + json);
            assertTrue(json.contains("\"origin\": \"EXTERNAL\""), "the clone origin is written: " + json);
            assertTrue(json.contains("\"origin\": \"DEEP_EXTERNAL\""), "the closure origin is written: " + json);

            final JsonModelDescriptorDefinition metaDef = JsonModelDescriptorDefinition.getInstance();
            final JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
            final WoodResolution reso = JsonParser.parse(resource, metaDef.getDescriptor(),
                    metaDef.getRootClass().getcName());
            final JsonModelDescriptor loaded = (JsonModelDescriptor) JsonBuilder
                    .buildInstance(metaDef.getModel(), true, reso.getAnswer());

            assertEquals(loaded.getImports(), java.util.List.of("modelA"));
            final JsonTypeDescriptor clone = loaded.getType(BOX);
            assertNotNull(clone, "the clone loads back - self-contained, no wiring needed");
            assertEquals(clone.getOrigin(), JsonTypeOrigin.EXTERNAL);
            assertEquals(clone.getFields().size(), 2);
            assertEquals(loaded.getType(NODE).getOrigin(), JsonTypeOrigin.DEEP_EXTERNAL);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /**
     * Class-based lookup is the plain direct lookup in classes (F5-Fix from the live approach is obsolete):
     * clones live in the descriptor, not in B's classes - own classes are found, imported ones are not.
     */
    @Test
    public void testClassLookupIsDirectOwnOnly() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        assertNotNull(b.getJsonClass(SharedBox.class), "own class found by Class");
        assertNull(b.getJsonClass(SharedRefBox.class), "the imported clone is descriptor-level, not in classes");
        assertNull(b.getJsonClass(NODE));
    }

}
