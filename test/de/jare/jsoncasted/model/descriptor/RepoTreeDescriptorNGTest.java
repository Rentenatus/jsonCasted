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
import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.FieldKind;
import de.jare.jsoncasted.model.ImportMode;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.JsonRepo;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.item.JsonField;
import de.jare.jsoncasted.model.item.JsonMap;
import java.util.HashMap;
import java.util.Map;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the package tree in the model descriptor (package-tree.md, variant C4, first extension):
 * {@code JsonModel.describe()} presses own (OWN, non-primitive) types into the nested {@code classesRepo}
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

    /**
     * C5 (package-tree.md §3.6): describe()/buildRepoTrees classifies own types into the four level
     * repos — strategy marker → strategiesRepo, permittedValues → enumsRepo, implementors →
     * interfacesRepo, else classesRepo. The level is structural (repo membership).
     */
    @Test
    public void fourReposClassifiedByKind() {
        final JsonModelDescriptor d = new JsonModelDescriptor("kinds");
        final JsonTypeDescriptor cls = new JsonTypeDescriptor("de.jare.x.A");
        final JsonTypeDescriptor en = new JsonTypeDescriptor("de.jare.x.E");
        en.getPermittedValues().put("BASIS", "BASIS");
        final JsonTypeDescriptor iface = new JsonTypeDescriptor("de.jare.x.I");
        iface.addImplementor(cls);
        final JsonTypeDescriptor strat = new JsonTypeDescriptor("de.jare.x.S");
        strat.setStrategy(true);
        d.addType(cls);
        d.addType(en);
        d.addType(iface);
        d.addType(strat);

        JsonModelDescriptor.buildRepoTrees(d, null);

        assertTrue(treeContains(d.getClassesRepo(), "de.jare.x.A"), "plain class → classesRepo");
        assertTrue(treeContains(d.getEnumsRepo(), "de.jare.x.E"), "permittedValues → enumsRepo");
        assertTrue(treeContains(d.getInterfacesRepo(), "de.jare.x.I"), "implementors → interfacesRepo");
        assertTrue(treeContains(d.getStrategiesRepo(), "de.jare.x.S"), "strategy marker → strategiesRepo");

        // model-first enums are primitive-flagged (nodeType STRING) but modeled types:
        // they must land in enumsRepo, not stay in the flat map (regression: sandbox musterrk)
        final JsonTypeDescriptor primEnum = new JsonTypeDescriptor("de.jare.x.PrimEnum");
        primEnum.withPrimitive(true);
        primEnum.getPermittedValues().put("A", "A");
        d.addType(primEnum);
        JsonModelDescriptor.buildRepoTrees(d, null);
        assertTrue(treeContains(d.getEnumsRepo(), "de.jare.x.PrimEnum"), "primitive-flagged own enum → enumsRepo");
        assertFalse(JsonModelDescriptor.staysInFlatMap(primEnum, "de.jare.x.PrimEnum"), "own enum does not stay in flat map");
        final JsonTypeDescriptor basic = new JsonTypeDescriptor("String");
        basic.withPrimitive(true);
        assertTrue(JsonModelDescriptor.staysInFlatMap(basic, "String"), "basic primitive stays in flat map");
    }

    /**
     * C5 (review F2): empty level repos are not persisted — a class-only model carries no
     * {@code enumsRepo:{}} noise in the file.
     */
    @Test
    public void emptyLevelReposAreNotPersisted() throws Exception {
        final JsonModel m = new JsonModel("emptyRepos");
        m.addBasicModel();
        m.newJsonReflect(SharedBox.class);
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final String json = JsonObjectWriter.writeToString(m.describe().persistedView(), def, def.getRootClass());
        assertTrue(json.contains("\"classesRepo\""), "classesRepo persisted");
        assertFalse(json.contains("\"enumsRepo\""), "empty enumsRepo not persisted");
        assertFalse(json.contains("\"interfacesRepo\""), "empty interfacesRepo not persisted");
        assertFalse(json.contains("\"strategiesRepo\""), "empty strategiesRepo not persisted");
        assertFalse(json.contains("\"rootRepo\""), "no rootRepo key persisted");
    }

    /**
     * C5 / review F4: renaming a package segment must propagate to the same path in ALL four level
     * repos (a class and an enum may live in the same package in different repos).
     */
    @Test
    public void renameRepoSegmentPropagatesAcrossAllLevelRepos() {
        final JsonModelDescriptor d = new JsonModelDescriptor("renameTest");
        final JsonTypeDescriptor cls = new JsonTypeDescriptor("de.jare.x.A");
        final JsonTypeDescriptor en = new JsonTypeDescriptor("de.jare.x.E");
        en.getPermittedValues().put("BASIS", "BASIS");
        d.addType(cls);
        d.addType(en);
        JsonModelDescriptor.buildRepoTrees(d, null);
        // both repos collapsed to root name "de.jare.x" (single chain holding the leaf package)
        assertEquals(d.getClassesRepo().getRepoName(), "de.jare.x");
        assertEquals(d.getEnumsRepo().getRepoName(), "de.jare.x");

        final int renamed = d.renameRepoSegment("de.jare.x", "y");

        assertEquals(renamed, 2, "segment renamed in classesRepo AND enumsRepo");
        assertEquals(d.getClassesRepo().getRepoName(), "y");
        assertEquals(d.getEnumsRepo().getRepoName(), "y");
        assertTrue(treeContains(d.getClassesRepo(), "de.jare.x.A"), "leaf type name unchanged (FQN is derived)");
        assertTrue(treeContains(d.getEnumsRepo(), "de.jare.x.E"), "enum leaf unchanged");
    }

    /**
     * R3-3: renameRepoSegment on a nested (uncollapsed) path, and IAE on an invalid segment name.
     */
    @Test
    public void renameRepoSegmentNestedPathAndValidation() {
        final JsonModelDescriptor d = new JsonModelDescriptor("renameNested");
        d.addType(new JsonTypeDescriptor("de.jare.x.A"));
        d.addType(new JsonTypeDescriptor("de.jare.y.B")); // second branch: root stays unnamed
        JsonModelDescriptor.buildRepoTrees(d, null);
        assertEquals(d.getClassesRepo().getRepoName(), "de.jare", "single chain collapses up to the branch point");

        assertEquals(d.renameRepoSegment("de.jare.x", "z"), 1, "nested segment renamed once");
        final JsonRepo jare = d.getClassesRepo(); // collapsed root carries the prefix
        assertNotNull(jare, "root present");
        assertNotNull(child(jare, "z"), "x renamed to z");
        assertNull(child(jare, "x"), "old segment gone");
        assertTrue(treeContains(d.getClassesRepo(), "de.jare.x.A"), "leaf type name unchanged");

        try {
            d.renameRepoSegment("de.jare.z", "9bad");
            fail("invalid segment name must throw");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    /**
     * R3-2: removeType removes the leaf from the repo trees too (not only from the flat map).
     */
    @Test
    public void removeTypeAlsoRemovesLeafFromRepoTrees() {
        final JsonModelDescriptor d = new JsonModelDescriptor("removeLeaf");
        d.addType(new JsonTypeDescriptor("de.jare.x.A"));
        JsonModelDescriptor.buildRepoTrees(d, null);
        assertTrue(treeContains(d.getClassesRepo(), "de.jare.x.A"));

        assertNotNull(d.removeType("de.jare.x.A"));
        assertNull(d.getType("de.jare.x.A"), "gone from map");
        assertFalse(treeContains(d.getClassesRepo(), "de.jare.x.A"), "gone from classesRepo tree");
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
     * describe() builds the classesRepo tree: own types grouped by package path, basic/primitive/Object and
     * EXTERNAL clones only in the flat map, in-memory map stays complete.
     */
    public static class PrefixA {
        public String x;
    }

    public static class PrefixB {
        public String y;
    }

    @Test
    public void commonPackagePrefixCollapsesIntoRootRepoName() {
        final JsonModel m = new JsonModel("prefixTest");
        m.addBasicModel();
        m.newJsonReflectIndividually(PrefixA.class, "de.jare.jsoncasted.demo.A");
        m.newJsonReflectIndividually(PrefixB.class, "de.jare.jsoncasted.other.B");
        final JsonModelDescriptor desc = m.describe();
        desc.normalizeRepoTree();
        final JsonRepo root = desc.getClassesRepo();
        assertEquals(root.getRepoName(), "de.jare.jsoncasted", "common prefix collapsed into the root repo name");
        assertTrue(root.getContents().isEmpty(), "no types in the root package");
        assertNotNull(child(root, "demo"), "demo is now a direct child of the collapsed root");
        assertNotNull(child(root, "other"), "other is a direct child too");
        assertTrue(treeContains(root, "de.jare.jsoncasted.demo.A"));
        assertTrue(treeContains(root, "de.jare.jsoncasted.other.B"));
    }

    @Test
    public void collapseIsMaximalWhenAllTypesShareOneLeafPackage() {
        final JsonModel m = new JsonModel("maxCollapseTest");
        m.addBasicModel();
        m.newJsonReflectIndividually(PrefixA.class, "de.jare.jsoncasted.demo.A");
        m.newJsonReflectIndividually(PrefixB.class, "de.jare.jsoncasted.demo.sub.B");
        final JsonModelDescriptor desc = m.describe();
        desc.normalizeRepoTree();
        // the chain is absorbed until the node holding types: root = de.jare.jsoncasted.demo, A in root contents
        assertEquals(desc.getClassesRepo().getRepoName(), "de.jare.jsoncasted.demo");
        assertTrue(treeContains(desc.getClassesRepo(), "de.jare.jsoncasted.demo.A"));
        assertTrue(treeContains(desc.getClassesRepo(), "de.jare.jsoncasted.demo.sub.B"));
    }

    @Test
    public void noCollapseWhenDefaultPackageHasTypes() {
        // a type whose (builder-resolved or own) package is "" stops the collapse at the root
        final JsonModelDescriptor desc = new JsonModelDescriptor("noCollapseTest");
        desc.addType(new JsonTypeDescriptor("DefaultPkg"));
        desc.addType(new JsonTypeDescriptor("de.jare.jsoncasted.demo.A"));
        JsonModelDescriptor.buildRepoTrees(desc, null);
        final JsonRepo root = desc.getClassesRepo();
        assertEquals(root.getRepoName(), "", "root stays unnamed when a type lives in the default package");
        assertTrue(treeContains(root, "DefaultPkg"));
        assertNotNull(child(root, "de"), "full chain stays below the unnamed root");
    }

    @Test
    public void simpleNamedTypeIsPlacedByBuilderPackage() {
        final JsonModel m = new JsonModel("simpleNameTest");
        m.addBasicModel();
        // registered under the simple name only — the builder knows the real class de.jare.impltest.lib.SharedBox
        m.newJsonReflectIndividually(SharedBox.class, "SharedBox");
        final JsonModelDescriptor desc = m.describe();
        assertNotNull(desc.getType("SharedBox"), "flat map keeps the simple type name");
        final JsonRepo root = desc.getClassesRepo();
        // single type -> the whole builder-resolved package chain collapses into the root name
        assertEquals(root.getRepoName(), "de.jare.impltest.lib", "builder-resolved package collapsed into root");
        assertTrue(root.getContents().stream().anyMatch(
                c -> c instanceof JsonTypeDescriptor t && "SharedBox".equals(t.getTypeName())),
                "SharedBox sits in the collapsed root (= its real package), not in the default package");
    }

    @Test
    public void syncRepoTreeWithMapMergesBothDirections() {
        // hand-edited file: tree exists but the flat map has an own type the tree does not know,
        // and the tree has a leaf the map does not know
        final JsonModelDescriptor desc = new JsonModelDescriptor("syncTest");
        final JsonTypeDescriptor inMapOnly = new JsonTypeDescriptor("de.jare.sync.maponly.A");
        final JsonTypeDescriptor inTreeOnly = new JsonTypeDescriptor("de.jare.sync.treeonly.B");
        desc.addType(inMapOnly);
        final JsonRepo root = new JsonRepo("");
        final JsonRepo sync = childRepoForTest(root, "de");
        childRepoForTest(sync, "jare");
        // place treeonly.B under de/jare/sync
        final JsonRepo syncNode = childRepoForTest(childRepoForTest(root, "de"), "jare");
        childRepoForTest(syncNode, "sync").getContents().add(inTreeOnly);
        desc.setClassesRepo(root);

        desc.syncRepoTreeWithMap();

        assertNotNull(desc.getType("de.jare.sync.treeonly.B"), "tree leaf flattened into the map");
        assertTrue(treeContains(desc.getClassesRepo(), "de.jare.sync.maponly.A"),
                "map-only own type inserted into the tree at its package path");
        assertTrue(treeContains(desc.getClassesRepo(), "de.jare.sync.treeonly.B"), "tree leaf stays");
    }

    private static JsonRepo childRepoForTest(JsonRepo parent, String segment) {
        for (JsonRepo sub : parent.getSubRepos()) {
            if (segment.equals(sub.getRepoName())) {
                return sub;
            }
        }
        final JsonRepo created = new JsonRepo(segment);
        parent.getSubRepos().add(created);
        return created;
    }

    @Test
    public void describePressesOwnTypesIntoRepoTree() {
        final JsonModelDescriptor desc = modelWithImport().describe();
        final JsonRepo root = desc.getClassesRepo();
        assertNotNull(root, "describe() builds the classesRepo tree");
        // common prefix de.jare collapsed into the root repo name (UX optimization)
        assertEquals(root.getRepoName(), "de.jare", "common prefix collapsed into the root repo name");

        final String box = SharedBox.class.getTypeName();
        final String dsl = DslComparatorDef.class.getTypeName();
        assertTrue(treeContains(root, box), "own type in tree: " + box);
        assertTrue(treeContains(root, dsl), "own type in tree: " + dsl);

        // path structure below the collapsed root: impltest -> lib (SharedBox), jsoncasted -> sst -> dsl
        final JsonRepo impltest = child(root, "impltest");
        assertNotNull(impltest, "segment impltest");
        final JsonRepo lib = child(impltest, "lib");
        assertNotNull(lib, "segment lib");
        final JsonRepo jsoncasted = child(root, "jsoncasted");
        assertNotNull(jsoncasted, "segment jsoncasted");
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
     * Roundtrip step 2: the persisted file carries own types ONLY in the classesRepo tree; the flat
     * describedTypes map holds only non-modeled types (basic/primitive, EXTERNAL clones). After load,
     * normalizeRepoTree() merges the tree back into the in-memory map.
     */
    @Test
    public void repoTreeSurvivesWriteReadRoundtrip() throws Exception {
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final JsonModelDescriptor desc = modelWithImport().describe();
        final String json = JsonObjectWriter.writeToString(desc.persistedView(), def, def.getRootClass());
        assertTrue(json.contains("\"classesRepo\""), "classesRepo is persisted into the description file");

        final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor reloaded =
                (JsonModelDescriptor) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());

        // persisted flat map holds no own types - they live only in the tree
        assertNull(reloaded.getType(SharedBox.class.getTypeName()), "own type not in the persisted flat map");
        assertNotNull(reloaded.getClassesRepo(), "classesRepo read back from file");
        assertTrue(treeContains(reloaded.getClassesRepo(), SharedBox.class.getTypeName()), "own type as tree leaf");
        assertFalse(treeContains(reloaded.getClassesRepo(), "String"), "basic type not in tree");
        assertNotNull(reloaded.getType("String"), "basic type in persisted map");
        assertNotNull(reloaded.getType(SharedRefBox.class.getTypeName()), "EXTERNAL clone in persisted map");

        // normalize: tree flattened back into the in-memory map
        reloaded.normalizeRepoTree();
        assertNotNull(reloaded.getType(SharedBox.class.getTypeName()), "own type flattened into the map by normalize");
        assertNotNull(reloaded.getType(SharedRefBox.class.getTypeName()), "clone still in map");
        assertNotNull(reloaded.getType("String"), "basic type still in map");
    }

    /**
     * Legacy format: a description file with a complete flat map and no repo tree still reads correctly;
     * normalizeRepoTree() builds the tree from the map in-memory.
     */
    @Test
    public void legacyFlatMapFileStillReadable() throws Exception {
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final JsonModelDescriptor desc = modelWithImport().describe();
        desc.setClassesRepo(null); desc.setInterfacesRepo(null); desc.setEnumsRepo(null); desc.setStrategiesRepo(null); // simulate a legacy file: complete flat map, no tree
        final String legacyJson = JsonObjectWriter.writeToString(desc, def, def.getRootClass());
        assertFalse(legacyJson.contains("\"rootRepo\""), "legacy flat file has no repo keys");

        final JsonResource raw = JsonParserService.parse(legacyJson, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor reloaded =
                (JsonModelDescriptor) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());
        assertNull(reloaded.getClassesRepo(), "legacy file has no tree");
        assertNotNull(reloaded.getType(SharedBox.class.getTypeName()), "legacy map is complete on load");

        reloaded.normalizeRepoTree();
        assertNotNull(reloaded.getClassesRepo(), "tree built from legacy map");
        assertTrue(treeContains(reloaded.getClassesRepo(), SharedBox.class.getTypeName()), "own type in tree after normalize");
        assertNotNull(reloaded.getType(SharedBox.class.getTypeName()), "map stays complete");
    }

    /**
     * Field kind and collection sharing policies are persisted in the description file: a bundle running from
     * a file-based model description must round-trip DEFINITIONAL/REFERENCE kinds and sameCollection flags,
     * otherwise a rebuilt JsonModel falls back to constructor defaults and the writer would inline instead of
     * link (duplicate _woodObjectId risk).
     */
    @Test
    public void fieldKindAndCollectionFlagsSurviveWriteReadRoundtrip() throws Exception {
        final JsonModel m = new JsonModel("kindTest");
        m.addBasicModel();
        final JsonClass node = m.newJsonReflect(SharedNode.class);
        node.addField("text", m.getJsonClass("String"));
        final JsonClass box = m.newJsonReflect(SharedBox.class);
        box.addField("inner", node);
        final JsonMap registry = m.newRawJsonMapIndividually((new JsonInstance<SharedNode>()).getClass(), (String) null, node);
        final JsonField regField = box.addField("kindRegistry", registry);
        regField.makeAsDefinitional();
        final JsonField refField = box.addField("kindRef", node);
        refField.makeAsReference();
        final JsonField listField = box.addField("kindTags", m.getJsonClass("String"), JsonCollectionType.LIST);
        listField.withSameCollection(false);

        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final JsonModelDescriptor desc = m.describe();
        final String json = JsonObjectWriter.writeToString(desc.persistedView(), def, def.getRootClass());
        assertTrue(json.contains("\"kind\": \"DEFINITIONAL\""), "kind DEFINITIONAL persisted into the file");
        assertTrue(json.contains("\"kind\": \"REFERENCE\""), "kind REFERENCE persisted into the file");
        assertTrue(json.contains("\"kind\": \"CONTAINMENT\""), "kind CONTAINMENT persisted into the file");
        assertTrue(json.contains("\"sameCollection\": false"), "sameCollection=false persisted into the file");

        final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor reloaded =
                (JsonModelDescriptor) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());
        reloaded.normalizeRepoTree();
        final JsonTypeDescriptor boxD = reloaded.getType(SharedBox.class.getTypeName());
        assertNotNull(boxD, "SharedBox reloaded");
        final Map<String, JsonFieldDescriptor> byName = new HashMap<>();
        for (JsonFieldDescriptor fd : boxD.getFields()) {
            byName.put(fd.getFieldName(), fd);
        }
        assertEquals(byName.get("kindRegistry").getKind(), FieldKind.DEFINITIONAL, "DEFINITIONAL roundtrip");
        assertEquals(byName.get("kindRef").getKind(), FieldKind.REFERENCE, "REFERENCE roundtrip");
        assertEquals(byName.get("inner").getKind(), FieldKind.CONTAINMENT, "CONTAINMENT roundtrip");
        assertFalse(byName.get("kindTags").isSameCollection(), "sameCollection=false roundtrip");
        assertTrue(byName.get("inner").isSameCollection(), "default sameCollection=true roundtrip");
    }
}
