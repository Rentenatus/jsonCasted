/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.debug.JsonDebugLevel;
import de.jare.impltest.lib.SharedBox;
import de.jare.impltest.lib.SharedNode;
import de.jare.impltest.lib.SharedRefBox;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.ImportMode;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.JsonRepo;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the package tree in the model descriptor (package-tree.md, variant C4, first extension):
 * {@code JsonModel.describe()} presses own (OWN, non-primitive) types into the nested {@code rootRepo}
 * structure by package segment. Basic/primitive types, the root Object and EXTERNAL/DEEP_EXTERNAL clones
 * stay in the flat {@code describedTypes} map and never enter the tree. The tree survives a
 * write/read roundtrip through the description file format.
 *
 * @author Janusch Rentenatus
 */
public class RepoTreeDescriptorNGTest {

    private static JsonRepo child(JsonRepo repo, String name) {
        for (JsonRepo sub : repo.getSubRepos()) {
            if (name.equals(sub.getRepoName())) {
                return sub;
            }
        }
        return null;
    }

    private static boolean treeContains(JsonRepo repo, String typeName) {
        if (repo.getContents() != null) {
            for (Object c : repo.getContents()) {
                if (c instanceof JsonTypeDescriptor t && typeName.equals(t.getTypeName())) {
                    return true;
                }
            }
        }
        if (repo.getSubRepos() != null) {
            for (JsonRepo sub : repo.getSubRepos()) {
                if (treeContains(sub, typeName)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static JsonModel modelWithImport() {
        final JsonModel a = new JsonModel("modelA");
        a.addBasicModel();
        final JsonClass base = a.newJsonReflect(SharedNode.class);
        base.addField("text", a.getJsonClass("String"));
        final JsonClass tarif = a.newJsonReflect(SharedRefBox.class);
        tarif.addField("left", base);
        tarif.asPublic();

        final JsonModel b = new JsonModel("modelB");
        b.addBasicModel();
        final JsonClass own = b.newJsonReflect(SharedBox.class); // de.jare.impltest.lib.SharedBox
        own.addField("left", b.getJsonClass("String"), JsonCollectionType.LIST);
        b.newJsonReflect(DslComparatorDef.class); // de.jare.jsoncasted.sst.dsl.DslComparatorDef
        b.importPublics(a, ImportMode.FULL);
        return b;
    }

    /**
     * describe() builds the rootRepo tree: own types grouped by package path, basic/primitive/Object and
     * EXTERNAL clones only in the flat map, in-memory map stays complete.
     */
    @Test
    public void describePressesOwnTypesIntoRepoTree() {
        final JsonModelDescriptor desc = modelWithImport().describe();
        final JsonRepo root = desc.getRootRepo();
        assertNotNull(root, "describe() builds the rootRepo tree");
        assertEquals(root.getRepoName(), "", "root repo is the default package");

        final String box = SharedBox.class.getTypeName();
        final String dsl = DslComparatorDef.class.getTypeName();
        assertTrue(treeContains(root, box), "own type in tree: " + box);
        assertTrue(treeContains(root, dsl), "own type in tree: " + dsl);

        // path structure: de -> jare -> impltest -> lib (SharedBox)
        final JsonRepo de = child(root, "de");
        assertNotNull(de, "segment de");
        final JsonRepo jare = child(de, "jare");
        assertNotNull(jare, "segment jare");
        final JsonRepo impltest = child(jare, "impltest");
        assertNotNull(impltest, "segment impltest");
        final JsonRepo lib = child(impltest, "lib");
        assertNotNull(lib, "segment lib");
        assertTrue(lib.getContents().stream().anyMatch(
                c -> c instanceof JsonTypeDescriptor t && box.equals(t.getTypeName())), "SharedBox leaf under de.jare.impltest.lib");

        // basic/primitive and root Object are NOT in the tree, but in the flat map
        assertFalse(treeContains(root, "String"), "basic type never in tree");
        assertFalse(treeContains(root, "Double"), "primitive wrapper never in tree");
        assertFalse(treeContains(root, "Object"), "root Object never in tree");
        assertNotNull(desc.getType("String"));
        assertNotNull(desc.getType("Double"));

        // EXTERNAL clone is NOT in the tree, but in the map with origin EXTERNAL
        final String tarif = SharedRefBox.class.getTypeName();
        assertFalse(treeContains(root, tarif), "EXTERNAL clone stays in the flat map");
        final JsonTypeDescriptor clone = desc.getType(tarif);
        assertNotNull(clone, "clone in flat map");
        assertEquals(clone.getOrigin(), JsonTypeOrigin.EXTERNAL, "clone origin");

        // in-memory map stays complete: own + basic + clone
        assertTrue(desc.getTypeNames().contains(box));
        assertTrue(desc.getTypeNames().contains(tarif));

        // root Object is the quasi-<?> cast also at descriptor level (JsonTypeDescriptor.contains),
        // mirroring JsonUnknown.contains at model level - contents: LIST<Object> accepts any type leaf
        final JsonTypeDescriptor objectType = desc.getType("Object");
        assertNotNull(objectType, "root Object in map");
        assertTrue(objectType.contains(desc.getType(box)), "Object descriptor contains every type");
        assertTrue(objectType.contains(desc.getType(tarif)), "Object descriptor contains external clones too");
    }

    /**
     * Roundtrip step 2: the persisted file carries own types ONLY in the rootRepo tree; the flat
     * describedTypes map holds only non-modeled types (basic/primitive, EXTERNAL clones). After load,
     * normalizeRepoTree() merges the tree back into the in-memory map.
     */
    @Test
    public void repoTreeSurvivesWriteReadRoundtrip() throws Exception {
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final JsonModelDescriptor desc = modelWithImport().describe();
        final String json = JsonObjectWriter.writeToString(desc.persistedView(), def, def.getRootClass());
        assertTrue(json.contains("\"rootRepo\""), "rootRepo is persisted into the description file");

        final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor reloaded =
                (JsonModelDescriptor) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());

        // persisted flat map holds no own types - they live only in the tree
        assertNull(reloaded.getType(SharedBox.class.getTypeName()), "own type not in the persisted flat map");
        assertNotNull(reloaded.getRootRepo(), "rootRepo read back from file");
        assertTrue(treeContains(reloaded.getRootRepo(), SharedBox.class.getTypeName()), "own type as tree leaf");
        assertFalse(treeContains(reloaded.getRootRepo(), "String"), "basic type not in tree");
        assertNotNull(reloaded.getType("String"), "basic type in persisted map");
        assertNotNull(reloaded.getType(SharedRefBox.class.getTypeName()), "EXTERNAL clone in persisted map");

        // normalize: tree flattened back into the in-memory map
        reloaded.normalizeRepoTree();
        assertNotNull(reloaded.getType(SharedBox.class.getTypeName()), "own type flattened into the map by normalize");
        assertNotNull(reloaded.getType(SharedRefBox.class.getTypeName()), "clone still in map");
        assertNotNull(reloaded.getType("String"), "basic type still in map");
    }

    /**
     * Legacy format: a description file with a complete flat map and no rootRepo still reads correctly;
     * normalizeRepoTree() builds the tree from the map in-memory.
     */
    @Test
    public void legacyFlatMapFileStillReadable() throws Exception {
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final JsonModelDescriptor desc = modelWithImport().describe();
        desc.setRootRepo(null); // simulate a legacy file: complete flat map, no tree
        final String legacyJson = JsonObjectWriter.writeToString(desc, def, def.getRootClass());
        assertFalse(legacyJson.contains("\"rootRepo\""), "legacy file has no rootRepo");

        final JsonResource raw = JsonParserService.parse(legacyJson, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor reloaded =
                (JsonModelDescriptor) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());
        assertNull(reloaded.getRootRepo(), "legacy file has no tree");
        assertNotNull(reloaded.getType(SharedBox.class.getTypeName()), "legacy map is complete on load");

        reloaded.normalizeRepoTree();
        assertNotNull(reloaded.getRootRepo(), "tree built from legacy map");
        assertTrue(treeContains(reloaded.getRootRepo(), SharedBox.class.getTypeName()), "own type in tree after normalize");
        assertNotNull(reloaded.getType(SharedBox.class.getTypeName()), "map stays complete");
    }
}
