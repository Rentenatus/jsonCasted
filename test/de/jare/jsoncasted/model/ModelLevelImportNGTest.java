/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.jsoncasted.model;

import de.jare.impltest.lib.SharedBox;
import de.jare.impltest.lib.SharedNode;
import de.jare.impltest.lib.SharedRefBox;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Variante B of Clone-at-Import (dependent-models.md §11.1): {@link JsonModel#importPublics(JsonModel)} is a pure
 * model-level operation - it deep-clones the other model's PUBLIC types into {@code classes} and does NOT generate a
 * descriptor. The description is only built when {@code describe()}/{@code getOrCreateDescriptor()} is called
 * explicitly, and then it contains the clones with their origin.
 *
 * @author Janusch Rentenatus
 */
public class ModelLevelImportNGTest {

    private static final String NODE = SharedNode.class.getName();
    private static final String BOX = SharedRefBox.class.getName();

    private JsonModel modelA() {
        final JsonModel model = new JsonModel("modelA");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass base = model.newJsonReflect(SharedNode.class);
        base.addField("text", asString);
        final JsonClass tarif = model.newJsonReflect(SharedRefBox.class);
        tarif.addField("left", base);
        tarif.addField("right", base);
        tarif.asPublic();
        return model;
    }

    private JsonModel modelB(JsonModel a) {
        final JsonModel model = new JsonModel("modelB");
        model.addBasicModel();
        final JsonClass asString = model.getJsonClass("String");
        final JsonClass own = model.newJsonReflect(SharedBox.class);
        own.addField("left", asString, JsonCollectionType.LIST);
        model.importPublics(a, ImportMode.FULL);
        return model;
    }

    /**
     * No describe side effect: after importPublics the descriptor is still null; the clones already live in
     * classes. Only an explicit getOrCreateDescriptor() builds the description.
     */
    @Test
    public void testImportDoesNotGenerateDescriptor() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        assertNull(b.peekDescriptor(), "importPublics must not generate a descriptor (pure model-level operation)");
        assertNull(a.peekDescriptor(), "the source model is not described either");
        assertNotNull(b.getDeepClass(BOX), "the clone is already in classes at model level");
        assertEquals(b.getDeepClass(BOX).getOrigin(), JsonTypeOrigin.EXTERNAL);

        final JsonModelDescriptor desc = b.getOrCreateDescriptor();
        assertNotNull(desc.getType(BOX), "the explicit describe() picks the clone up");
        assertEquals(desc.getType(BOX).getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertEquals(desc.getImports(), java.util.List.of("modelA"), "imports provenance is written by describe()");
    }

    /**
     * The freeze problem is gone: model edits AFTER the import are visible in a later describe(). Adding a field
     * to B's own type after importPublics shows up in the descriptor.
     */
    @Test
    public void testLateModelEditsAfterImportAreSeen() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        assertNull(b.peekDescriptor());

        final JsonClass own = b.getJsonClass(SharedBox.class);
        own.addField("late", b.getJsonClass("String")); // edit AFTER the import

        final JsonModelDescriptor desc = b.getOrCreateDescriptor();
        final JsonTypeDescriptor ownDesc = desc.getType(SharedBox.class.getName());
        assertEquals(ownDesc.getFields().size(), 2, "the late field is described - no freeze at import time");
    }

    /**
     * Lookup split: getJsonClass/getJsonInter are own-only (external clones return null), getDeepClass/getDeepInter
     * also serve imported clones.
     */
    @Test
    public void testLookupSplitOwnOnlyVsDeep() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        assertNotNull(b.getJsonClass(SharedBox.class), "own type found by own-only lookup");
        assertNull(b.getJsonClass(SharedRefBox.class), "own-only lookup does not serve the import");
        assertNull(b.getJsonClass(NODE));
        assertNotNull(b.getDeepClass(SharedRefBox.class), "deep lookup serves the EXTERNAL clone");
        assertEquals(b.getDeepClass(SharedRefBox.class).getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertNotNull(b.getDeepClass(NODE), "closure clone is in classes too");
        assertEquals(b.getDeepClass(NODE).getOrigin(), JsonTypeOrigin.DEEP_EXTERNAL);
    }

    /**
     * The clone's field types are remapped to the importing model: the clone's "left" field references B's own
     * clone of SharedNode (not A's instance), and primitives resolve to B's own String.
     */
    @Test
    public void testCloneFieldTypesAreRemappedToTarget() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final JsonClass clone = b.getDeepClass(BOX);
        assertSame(clone.getField("left").getjType(), b.getDeepClass(NODE),
                "field type remapped to the clone in B, not to A's instance");
        final JsonClass nodeClone = b.getDeepClass(NODE);
        assertSame(nodeClone.getField("text").getjType(), b.getJsonClass("String"),
                "primitive field type resolves to B's own String");
        assertNotSame(clone, a.getDeepClass(BOX), "deep clone, not the shared instance");
    }

    /**
     * Model-level build guard: construct() on an external clone always fails - the type must be linked, not built.
     */
    @Test
    public void testConstructRefusesExternalClone() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);

        final JsonClass clone = b.getDeepClass(BOX);
        try {
            clone.construct(null, null);
            fail("construct on an external clone must throw");
        } catch (JsonBuildException expected) {
            assertTrue(expected.getMessage().contains("must be linked, not built"));
        }
    }

    /**
     * Provenance: the import is recorded on the model (imports list), independent of any descriptor.
     */
    @Test
    public void testImportProvenanceOnModel() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        assertEquals(b.getImports(), java.util.List.of("modelA"));
    }

    /**
     * Klon-Regeln (dependent-models.md §11): (1) Ein Klon ist nie PUBLIC - origin EXTERNAL ueberbügelt die
     * Visibility, damit B A kapselt und C (importiert B) A nicht kennt. (2) Bereits im Ziel gehostete Klassen
     * (own oder EXTERNAL aus anderem Import) werden akzeptiert, nie ueberklont.
     */
    @Test
    public void testEncapsulationChainAndNoOverclone() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a);
        b.getJsonClass(SharedBox.class.getName()).asPublic(); // B's eigener PUBLIC-Export

        // Klon-Regel 1: in B ist der EXTERNAL-Klon von BOX nicht PUBLIC
        final JsonClass boxInB = b.getDeepClass(BOX);
        assertEquals(boxInB.getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertEquals(boxInB.getVisibility(), JsonTypeVisibility.PROTECTED, "Klon ist nie PUBLIC - B kapselt A");

        // C importiert B: A's Typen kommen NICHT via B nach C (kein Re-Export), nur B's eigener PUBLIC-Export
        final JsonModel c = new JsonModel("modelC");
        c.addBasicModel();
        c.importPublics(b, ImportMode.FULL);
        assertNull(c.getDeepClass(BOX), "C kapselt B und kennt A nicht: kein Re-Export von A's Typen via B");
        final JsonClass ownInC = c.getDeepClass(SharedBox.class.getName());
        assertNotNull(ownInC);
        assertEquals(ownInC.getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertEquals(ownInC.getVisibility(), JsonTypeVisibility.PROTECTED, "Klon ist nie PUBLIC");

        // A direkt nach B importieren: BOX kommt als EXTERNAL an
        c.importPublics(a, ImportMode.FULL);
        final JsonClass boxInC = c.getDeepClass(BOX);
        assertNotNull(boxInC);
        assertEquals(boxInC.getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertEquals(boxInC.getVisibility(), JsonTypeVisibility.PROTECTED);
        assertEquals(c.getDeepClass(NODE).getOrigin(), JsonTypeOrigin.DEEP_EXTERNAL, "Huelle aus A kommt als DEEP_EXTERNAL");
        assertNotNull(boxInC.getField("left"), "Feld bleibt erhalten");

        // Klon-Regel 2: erneuter Import von B (hostet BOX ebenfalls als EXTERNAL) ueberklont nicht
        c.importPublics(b, ImportMode.FULL);
        assertSame(c.getDeepClass(BOX), boxInC, "bereits gehosteter EXTERNAL-Eintrag wird akzeptiert, kein Ueberklonen");
        assertSame(c.getDeepClass(BOX).getField("left").getjType(), c.getDeepClass(NODE));
    }

    /**
     * SURFACE_ONLY ist der DEFAULT von importPublics: Felder, deren Typ DEEP_EXTERNAL wuerde, werden gekappt und
     * der Typ wird gar nicht geklont; FULL behaelt die Huelle.
     */
    @Test
    public void testSurfaceOnlyIsDefault() {
        final JsonModel a = modelA();
        final JsonModel bSurface = new JsonModel("bSurface");
        bSurface.addBasicModel();
        bSurface.importPublics(a); // default = SURFACE_ONLY

        final JsonClass box = bSurface.getDeepClass(BOX);
        assertNotNull(box);
        assertEquals(box.getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertNull(box.getField("left"), "SURFACE_ONLY kappt Felder auf DEEP_EXTERNAL-Typen");
        assertNull(bSurface.getDeepClass(NODE), "die Huelle wird nicht geklont");

        final JsonModel bFull = new JsonModel("bFull");
        bFull.addBasicModel();
        bFull.importPublics(a, ImportMode.FULL);
        assertNotNull(bFull.getDeepClass(BOX).getField("left"), "FULL behaelt die Felder");
        assertEquals(bFull.getDeepClass(NODE).getOrigin(), JsonTypeOrigin.DEEP_EXTERNAL);
    }

    /**
     * SURFACE_ONLY behaelt ein Feld, dessen Typ das Ziel bereits hostet (own oder EXTERNAL aus anderem Import)
     * und remappt es auf den gehosteten Eintrag.
     */
    @Test
    public void testSurfaceOnlyKeepsFieldsToHostedTypes() {
        final JsonModel a = modelA();
        final JsonModel b = modelB(a); // B hostet BOX als EXTERNAL (FULL)
        // B's eigener PUBLIC-Typ mit Feld auf den EXTERNAL-Typ BOX
        final JsonClass ownB = b.getJsonClass(SharedBox.class.getName());
        ownB.asPublic();
        ownB.addField("ref", b.getDeepClass(BOX));

        final JsonModel c = new JsonModel("modelC");
        c.addBasicModel();
        c.importPublics(a, ImportMode.FULL); // C hostet BOX als EXTERNAL aus A
        final JsonClass boxInC = c.getDeepClass(BOX);

        c.importPublics(b); // default SURFACE_ONLY
        final JsonClass ownInC = c.getDeepClass(SharedBox.class.getName());
        assertNotNull(ownInC);
        assertNotNull(ownInC.getField("ref"), "Feld auf gehosteten Typ bleibt in SURFACE_ONLY erhalten");
        assertSame(ownInC.getField("ref").getjType(), boxInC, "remappt auf den bereits gehosteten EXTERNAL-Eintrag");
    }

    /**
     * cleanUpExternals() nach FULL-Import (dependent-models.md §11): entfernt die DEEP_EXTERNAL-Hülle und alle
     * Felder, die darauf zeigen - vor describe(). EXTERNAL-Einträge bleiben stehen.
     */
    @Test
    public void testCleanUpExternalsAfterFullImport() {
        final JsonModel a = modelA();
        final JsonModel b = new JsonModel("bClean");
        b.addBasicModel();
        b.importPublics(a, ImportMode.FULL);
        assertNotNull(b.getDeepClass(NODE), "FULL: Huelle ist da");

        final int removed = b.cleanUpExternals();
        assertEquals(removed, 1, "genau die DEEP_EXTERNAL-Huelle (NODE) wird entfernt");
        assertNull(b.getDeepClass(NODE));
        final JsonClass box = b.getDeepClass(BOX);
        assertNotNull(box, "EXTERNAL-Eintrag bleibt");
        assertEquals(box.getOrigin(), JsonTypeOrigin.EXTERNAL);
        assertNull(box.getField("left"), "Felder auf DEEP_EXTERNAL sind gekappt");
        assertNull(box.getField("right"));

        assertNull(b.getOrCreateDescriptor().getType(NODE), "describe() ist konsistent: kein NODE im Descriptor");
        assertNotNull(b.getOrCreateDescriptor().getType(BOX));
    }
}
