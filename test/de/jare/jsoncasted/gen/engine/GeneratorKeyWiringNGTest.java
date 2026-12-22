/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.gen.EmitNode;
import de.jare.jsoncasted.gen.Generator;
import de.jare.jsoncasted.gen.GeneratorRule;
import de.jare.jsoncasted.gen.GeneratorSet;
import de.jare.jsoncasted.gen.GeneratorSetDefinition;
import de.jare.jsoncasted.gen.IfNode;
import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.gen.TemplateKinds;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonClass;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the generator key wiring (generation-levels.md §2): the descriptor's {@code generators}
 * map (level repo → {@code GeneratorSet.name} key) propagates from {@code JsonModel} through
 * {@code describe()} into the persisted view and back; {@link GeneratorSets} indexes the bundle's gen
 * partition by NAME (never file name); the engine's bundle-level entry point dispatches per level
 * repo, derives the output mode (M2 → WHOLESALE, M1a → MERGE artifacts) and falls back to the single
 * default set when no map is present.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorKeyWiringNGTest {

    public static class A {
        public String title;
    }

    public enum Kind { X }

    private static JsonModelDescriptor classModel() {
        final JsonModel m = new JsonModel("keyTest");
        m.addBasicModel();
        final JsonClass a = m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        a.addField("title", m.getJsonClass("String"));
        return m.describe();
    }

    private static GeneratorSet namedSet(String name, String bodyLine) {
        final GeneratorSet set = new GeneratorSet();
        set.setName(name);
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final Generator gen = new Generator();
        gen.setName("body");
        final IfNode root = new IfNode();
        root.setThenBody(List.of(new EmitNode(bodyLine), new EmitNode("}")));
        gen.setBody(root);
        rule.setGenerators(List.of(gen));
        set.setRules(List.of(rule));
        return set;
    }

    @Test
    public void generatorsMapPropagatesFromModelToDescriptorAndPersists() throws Exception {
        final JsonModel m = new JsonModel("keyPersist");
        m.addBasicModel();
        final JsonClass a = m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        a.addField("title", m.getJsonClass("String"));
        m.addGenerator("classes", "m2-class");
        m.addGenerator("enums", "m1a-enum");

        final JsonModelDescriptor d = m.describe();
        assertEquals(d.generatorKeyOf("classes"), "m2-class");
        assertEquals(d.generatorKeyOf("enums"), "m1a-enum");
        assertEquals(d.getGenerators().size(), 2);

        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final String json = JsonObjectWriter.writeToString(d.persistedView(), def, def.getRootClass());
        assertTrue(json.contains("\"generators\""), "generators map persisted: " + json);
        assertTrue(json.contains("m2-class"), "key persisted by value");

        final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(),
                JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor back = (JsonModelDescriptor) JsonBuilder.buildInstance(def.getModel(), false,
                res.getAnswer());
        assertEquals(back.generatorKeyOf("classes"), "m2-class", "generators map survives the roundtrip");
        assertEquals(back.generatorKeyOf("enums"), "m1a-enum");
    }

    @Test
    public void repoKeyOfMapsLevelRepoRoots() {
        final JsonModelDescriptor d = classModel();
        assertEquals(d.repoKeyOf(d.getClassesRepo()), "classes");
        assertEquals(d.repoKeyOf(d.getEnumsRepo()), "enums");
        assertEquals(d.repoKeyOf(d.getInterfacesRepo()), "interfaces");
        assertEquals(d.repoKeyOf(d.getStrategiesRepo()), "strategies");
        assertNull(d.repoKeyOf(null), "foreign repo object is not a level repo");
    }

    @Test
    public void generatorSetsIndexResolveRequireByNameNotFileName() {
        final GeneratorSet m2 = namedSet("m2-class", "// m2");
        final GeneratorSet m1a = namedSet("m1a-enum", "// m1a");
        final Map<String, GeneratorSet> byName = GeneratorSets.indexByName(List.of(m2, m1a));
        assertSame(GeneratorSets.resolve(byName, "m2-class"), m2);
        assertSame(GeneratorSets.require(byName, "m1a-enum"), m1a);
        assertNull(GeneratorSets.resolve(byName, "m2-class.java"), "file names are NOT keys");
        assertThrows(GenException.class, () -> GeneratorSets.require(byName, "nope"));
        assertThrows("duplicate generator names are a configuration error", GenException.class,
                () -> GeneratorSets.indexByName(List.of(m2, namedSet("m2-class", "// dup"))));
        assertThrows("blank names are rejected", GenException.class,
                () -> GeneratorSets.indexByName(List.of(namedSet(" ", "// blank"))));
    }

    @Test
    public void loadFromDirIndexesGenPartitionByDocumentName() throws Exception {
        final Path dir = Files.createTempDirectory("genpartition");
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        Files.writeString(dir.resolve("aaa-first-file.json"),
                JsonObjectWriter.writeToString(namedSet("m2-class", "// m2"), def, def.getRootClass()));
        Files.writeString(dir.resolve("zzz-second-file.json"),
                JsonObjectWriter.writeToString(namedSet("m1a-enum", "// m1a"), def, def.getRootClass()));

        final Map<String, GeneratorSet> byName = GeneratorSets.loadFromDir(dir);
        assertEquals(byName.keySet().stream().sorted().toList(), List.of("m1a-enum", "m2-class"),
                "index keys come from the documents' name field, not the file names");

        Files.writeString(dir.resolve("not-a-generator.json"), "{\"foo\": 1}");
        assertThrows("a non-generator json in the gen partition fails loudly", GenException.class,
                () -> GeneratorSets.loadFromDir(dir));
        assertTrue(GeneratorSets.loadFromDir(dir.resolve("missing")).isEmpty(), "missing dir = empty index");
    }

    @Test
    public void engineDispatchesPerLevelRepoByGeneratorsKey() {
        final JsonModelDescriptor d = classModel();
        d.setGenerators(new HashMap<>(Map.of("classes", "m2-class")));

        final GeneratorSet m2 = namedSet("m2-class", "public class ${simpleName} {");
        final Map<String, GeneratorSet> byName = GeneratorSets.indexByName(List.of(m2));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, k -> GeneratorSets.resolve(byName, k));
        assertEquals(artifacts.size(), 1, "only the classes repo is dispatched: " + artifacts);
        assertTrue(artifacts.get(0).getRelativePath().endsWith("de/jare/demo/A.java"));
        assertTrue(artifacts.get(0).getContent().contains("public class A {"));
    }

    @Test
    public void unknownGeneratorKeyFailsLoudly() {
        final JsonModelDescriptor d = classModel();
        d.setGenerators(new HashMap<>(Map.of("classes", "typo-key")));
        final GeneratorEngine engine = new GeneratorEngine();
        final GenException ex = expectThrows(GenException.class,
                () -> engine.generate(d, k -> GeneratorSets.require(GeneratorSets.indexByName(List.of(namedSet("m2", "//"))), k)));
        assertTrue(ex.getMessage().contains("typo-key"), "message names the offending key: " + ex.getMessage());
    }

    @Test
    public void m1aLevelRepoProducesMergeModeArtifacts() {
        final JsonModel m = new JsonModel("m1aMerge");
        m.addBasicModel();
        m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        m.newJsonEnumByName(Kind.class);
        final JsonModelDescriptor d = m.describe();
        d.getType(Kind.class.getTypeName()).getPermittedValues().put("X", "X");
        d.normalizeRepoTree();
        assertTrue(JsonModelDescriptor.repoHasTypes(d.getEnumsRepo()), "enum classified into enumsRepo");
        d.setGenerators(new HashMap<>(Map.of("classes", "m2", "enums", "m1a")));

        final Map<String, GeneratorSet> byName = GeneratorSets.indexByName(
                List.of(namedSet("m2", "// m2"), namedSet("m1a", "// m1a")));
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, k -> GeneratorSets.resolve(byName, k));
        assertEquals(artifacts.size(), 2, "one artifact per level repo with types: " + artifacts);
        long mergeCount = artifacts.stream().filter(a -> a.getMode() == OverwriteMode.MERGE).count();
        assertEquals(mergeCount, 1, "exactly the enums-repo artifact is tagged MERGE: " + artifacts);
        long wholesaleCount = artifacts.stream().filter(a -> a.getMode() == OverwriteMode.WHOLESALE).count();
        assertEquals(wholesaleCount, 1, "the classes-repo artifact is WHOLESALE: " + artifacts);
    }

    @Test
    public void withoutGeneratorsMapTheDefaultSetRunsOverAllTypes() {
        final JsonModelDescriptor d = classModel();
        assertNull(d.getGenerators());
        final GeneratorSet fallback = namedSet("default", "public class ${simpleName} {");
        final boolean[] calledWithNull = { false };
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, k -> {
            calledWithNull[0] = k == null;
            return fallback;
        });
        assertTrue(calledWithNull[0], "resolver is asked for the null key (default set)");
        assertEquals(artifacts.size(), 1);
        assertTrue(artifacts.get(0).getContent().contains("public class A {"));
    }

    @Test
    public void missingKeyForALevelRepoGetsTheDefaultMessageNotUnknownKeyNull() {
        final JsonModelDescriptor d = classModel();
        // generators map exists but assigns no key to "classes" -> resolver.apply(null) -> require(null)
        d.setGenerators(new HashMap<>(Map.of("enums", "m1a")));
        final GenException ex = expectThrows(GenException.class,
                () -> new GeneratorEngine().generate(d, k -> GeneratorSets.require(
                        GeneratorSets.indexByName(List.of(namedSet("m1a", "// x"))), k)));
        assertTrue(ex.getMessage().contains("no generator key assigned"), "null key gets the default message: " + ex.getMessage());
        assertFalse(ex.getMessage().contains("'null'"), "not the misleading 'unknown key null': " + ex.getMessage());
    }

    @Test
    public void modeOfRepoKeyDerivesFromLevel() {
        assertEquals(GeneratorEngine.modeOfRepoKey("classes"), OverwriteMode.WHOLESALE);
        assertEquals(GeneratorEngine.modeOfRepoKey("interfaces"), OverwriteMode.WHOLESALE);
        assertEquals(GeneratorEngine.modeOfRepoKey("enums"), OverwriteMode.MERGE);
        assertEquals(GeneratorEngine.modeOfRepoKey("strategies"), OverwriteMode.MERGE);
    }
}
