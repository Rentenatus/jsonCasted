/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import de.jare.jsoncasted.gen.engine.GenArtifact;
import de.jare.jsoncasted.gen.engine.GenException;
import de.jare.jsoncasted.gen.engine.GeneratorEngine;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the generator interpreter engine (wjj docs/concepts/generator-as-model.md): scope
 * loops (TYPE/PACKAGE/MODEL), template walk (Emit lines + ${} interpolation, ForEach, If, Ref),
 * import side channel, fileName overrides, wholesale write.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorEngineNGTest {

    public static class A {
        public String title;
        public B other;
    }

    public static class B {
        public String note;
    }

    private static JsonModelDescriptor demoModel() {
        final JsonModel m = new JsonModel("genTest");
        m.addBasicModel();
        final JsonClass a = m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        a.withSkippingNulls(true); // A's fields become optional (required=false) for the If branch test
        a.addField("title", m.getJsonClass("String"));
        final JsonClass b = m.newJsonReflectIndividually(B.class, "de.jare.other.B");
        b.addField("note", m.getJsonClass("String"));
        a.addField("other", b); // cross-package reference -> import side channel
        return m.describe();
    }

    private static GeneratorSet classRuleSet() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("demo");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final Generator gen = new Generator();
        gen.setName("body");
        final ForEachNode fields = new ForEachNode();
        fields.setPath("fields");
        final IfNode req = new IfNode();
        final PredicateCondition cond = new PredicateCondition();
        cond.setPath("field.required");
        cond.setCalc("EQ");
        cond.setValue("true");
        req.setCondition(cond);
        req.setThenBody(List.of(new EmitNode("  // required ${field.typeName} ${field.fieldName}")));
        req.setElseBody(List.of(new EmitNode("  // optional ${field.typeName} ${field.fieldName}")));
        fields.setBody(List.of(req));
        gen.setBody(new IfNode());
        final IfNode root = (IfNode) gen.getBody();
        root.setThenBody(List.of(
                new EmitNode("public class ${simpleName} {"),
                fields,
                new EmitNode("}")));
        rule.setGenerators(new java.util.ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));
        return set;
    }

    private static GenArtifact artifact(List<GenArtifact> artifacts, String suffix) {
        return artifacts.stream().filter(a -> a.getRelativePath().endsWith(suffix)).findFirst()
                .orElseThrow(() -> new AssertionError("no artifact ending with " + suffix + " in " + artifacts));
    }

    @Test
    public void typeScopeGeneratesOneClassPerOwnTypeWithPackageAndImports() {
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), classRuleSet());
        assertEquals(artifacts.size(), 2, "one artifact per own type: " + artifacts);

        final GenArtifact a = artifact(artifacts, "de/jare/demo/A.java");
        assertTrue(a.getContent().startsWith(GeneratorEngine.GENERATED_HEADER), "generated header");
        assertTrue(a.getContent().contains("package de.jare.demo;"), "package line from the repo trees");
        assertTrue(a.getContent().contains("import de.jare.other.B;"), "import side channel for cross-package field type");
        assertTrue(a.getContent().contains("public class A {"), "class declaration via ${simpleName}");
        assertTrue(a.getContent().contains("// optional String title"), "optional field branch (skippingNulls)");
        assertTrue(a.getContent().contains("// optional de.jare.other.B other"), "optional field branch 2");
        assertTrue(artifact(artifacts, "de/jare/other/B.java").getContent().contains("// required String note"), "required field branch");
        assertTrue(a.getContent().contains("}"), "closing brace");

        final GenArtifact b = artifact(artifacts, "de/jare/other/B.java");
        assertTrue(b.getContent().contains("package de.jare.other;"));
        assertFalse(b.getContent().contains("import de.jare.demo.A;"), "no import of unused package");
    }

    /**
     * C5 regression (review F3): an own enum is primitive-flagged (nodeType STRING) but modeled
     * (enumsRepo) — a cross-package field referencing it MUST appear in the import side channel,
     * otherwise the generated class does not compile.
     */
    public enum Kind { X }

    @Test
    public void crossPackageEnumIsImportedNotSkipped() {
        final JsonModel m = new JsonModel("enumImport");
        m.addBasicModel();
        final JsonClass a = m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        // own enum in another package (primitive-flagged via nodeType STRING, permittedValues set)
        final JsonClass kind = m.newJsonEnumByName(Kind.class);
        a.addField("kind", kind);
        final JsonModelDescriptor d = m.describe();
        // model-first enums carry permittedValues in the description (primitive-flagged STRING);
        // set them here, then normalize classifies the enum into enumsRepo
        d.getType(Kind.class.getTypeName()).getPermittedValues().put("X", "X");
        d.normalizeRepoTree();
        assertTrue(JsonModelDescriptor.repoHasTypes(d.getEnumsRepo()), "enum classified into enumsRepo");

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, classRuleSet());
        final GenArtifact art = artifact(artifacts, "de/jare/demo/A.java");
        assertTrue(art.getContent().contains("import " + Kind.class.getTypeName() + ";"),
                "primitive-flagged own enum still imported cross-package: " + art.getContent());
    }

    /**
     * R3-1 regression: scope [REPO, TYPE] must NOT dedup repo nodes by package path across the four
     * level repos — a class and an enum in the SAME package live in classesRepo and enumsRepo as
     * distinct nodes, and both types must be generated.
     */
    @Test
    public void repoScopeDoesNotDedupAcrossLevelRepos() {
        final JsonModel m = new JsonModel("repoDedup");
        m.addBasicModel();
        m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        m.newJsonEnumByNameIndividually(Kind.class, "de.jare.demo.Kind"); // same package, enumsRepo
        final JsonModelDescriptor d = m.describe();
        d.getType("de.jare.demo.Kind").getPermittedValues().put("X", "X");
        d.normalizeRepoTree();

        final GeneratorSet set = new GeneratorSet();
        set.setName("repoType");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final ScopeSelector scope = new ScopeSelector();
        scope.setScopes(new java.util.ArrayList<>(List.of(Scope.REPO, Scope.TYPE)));
        rule.setScope(scope);
        final Generator gen = new Generator();
        gen.setName("body");
        gen.setBody(new EmitNode("// ${simpleName}"));
        rule.setGenerators(new java.util.ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, set);
        assertEquals(artifacts.size(), 2, "class AND enum from the same package, different level repos: " + artifacts);
        assertNotNull(artifact(artifacts, "de/jare/demo/A.java"));
        assertNotNull(artifact(artifacts, "de/jare/demo/Kind.java"));
    }

    @Test
    public void repoTypeScopeChainIteratesTypesPerRepo() {
        // scope path [REPO, TYPE]: the repo loop groups, the type loop brings only that repo's types
        final GeneratorSet set = new GeneratorSet();
        set.setName("repoType");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final ScopeSelector scope = new ScopeSelector();
        scope.setScopes(new java.util.ArrayList<>(List.of(Scope.REPO, Scope.TYPE)));
        rule.setScope(scope);
        final Generator gen = new Generator();
        gen.setName("body");
        gen.setBody(new EmitNode("// repo=${repo.repoName} type=${simpleName} pkg=${packageDecl}"));
        rule.setGenerators(new java.util.ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        assertEquals(artifacts.size(), 2, "one artifact per type: " + artifacts);
        final GenArtifact a = artifact(artifacts, "de/jare/demo/A.java");
        assertTrue(a.getContent().contains("// repo=demo type=A pkg=de.jare.demo"), a.getContent());
        final GenArtifact b = artifact(artifacts, "de/jare/other/B.java");
        assertTrue(b.getContent().contains("// repo=other type=B pkg=de.jare.other"), b.getContent());
        // package-info naming must NOT kick in for type elements under a repo frame
        assertFalse(a.getRelativePath().contains("package-info"), a.getRelativePath());

        // the selector filters still apply per type inside the repo loop
        scope.setPackagePattern("de.jare.other");
        final List<GenArtifact> filtered = new GeneratorEngine().generate(demoModel(), set);
        assertEquals(filtered.size(), 1, "packagePattern filters types within the repo loop: " + filtered);
        assertTrue(filtered.get(0).getRelativePath().endsWith("B.java"));
    }

    @Test
    public void internalDocumentViaParamCollectsIntoContextVariable() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("toc");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final ParamDefNode p = new ParamDefNode();
        p.setName("userParam88");
        p.setValue("");
        rule.setParams(new java.util.ArrayList<>(List.of(p)));

        final Generator collect = new Generator();
        collect.setName("collect");
        collect.setFileName("param:userParam88"); // internal document, not a file
        collect.setBody(new EmitNode("- ${simpleName} (${fqn})"));

        final Generator toc = new Generator();
        toc.setName("toc");
        toc.setBody(new EmitNode("// TOC for this artifact:"));
        toc.setBody(new EmitNode("// TOC:\n${userParam88}"));

        rule.setGenerators(new java.util.ArrayList<>(List.of(collect, toc)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        assertEquals(artifacts.size(), 2, "internal doc produces no file artifact: " + artifacts);
        final GenArtifact a = artifact(artifacts, "de/jare/demo/A.java");
        assertTrue(a.getContent().contains("// TOC:\n- A (de.jare.demo.A)"), a.getContent());
        // the param is a plain string in the context — a later LLM calculator could use it as prompt
        assertFalse(a.getContent().contains("param:userParam88"));
    }

    @Test
    public void settingsHeaderAndAutoImportsAreHonored() {
        final GeneratorSet set = classRuleSet();
        final GeneratorSettings settings = new GeneratorSettings();
        settings.setHeader(new java.util.ArrayList<>(List.of(
                "// (c) 2026 Example Corp — licensed under EPL-2.0",
                "// Generated by jc — do not edit")));
        settings.setAutoImports(false);
        set.setSettings(settings);

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        final GenArtifact a = artifact(artifacts, "de/jare/demo/A.java");
        assertTrue(a.getContent().startsWith("// (c) 2026 Example Corp"), a.getContent());
        assertTrue(a.getContent().contains("// Generated by jc"), a.getContent());
        assertFalse(a.getContent().contains("import de.jare.other.B;"), "autoImports=false suppresses imports: " + a.getContent());

        // default settings keep the classic header + imports
        final GeneratorSet classic = classRuleSet();
        final GenArtifact a2 = artifact(new GeneratorEngine().generate(demoModel(), classic), "de/jare/demo/A.java");
        assertTrue(a2.getContent().startsWith("// Generated by jc GeneratorEngine"), a2.getContent());
        assertTrue(a2.getContent().contains("import de.jare.other.B;"), a2.getContent());

        // empty header list = no header at all
        final GeneratorSet noHeader = classRuleSet();
        final GeneratorSettings nhSettings = new GeneratorSettings();
        nhSettings.setHeader(new java.util.ArrayList<>());
        noHeader.setSettings(nhSettings);
        final GenArtifact a3 = artifact(new GeneratorEngine().generate(demoModel(), noHeader), "de/jare/demo/A.java");
        assertFalse(a3.getContent().startsWith("//"), "empty header list suppresses the header: " + a3.getContent());
    }

    @Test
    public void llmConfigIsExposedAsContextVars() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("llmctx");
        final GeneratorSettings settings = new GeneratorSettings();
        final LlmConfig llm = new LlmConfig();
        llm.setProvider("ollama");
        llm.setEndpoint("http://localhost:11434");
        llm.setModel("llama3.2");
        llm.setTemperature(0.0);
        llm.setMaxTokens(512);
        llm.setApiKeyEnv("OLLAMA_KEY");
        settings.setLlm(llm);
        set.setSettings(settings);

        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.DOC);
        final ScopeSelector scope = new ScopeSelector();
        scope.setScope(Scope.MODEL);
        rule.setScope(scope);
        rule.setFileNamePattern("PROVENANCE.md");
        final Generator gen = new Generator();
        gen.setName("p");
        gen.setBody(new EmitNode("provider=${llmProvider} model=${llm.model}"));
        rule.setGenerators(new java.util.ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        assertTrue(artifacts.get(0).getContent().contains("provider=ollama model=llama3.2"), artifacts.get(0).getContent());
    }

    @Test
    public void packageScopeEmitsPackageInfoPerRepoAndModuleInfoAtRoot() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("pkg");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final ScopeSelector scope = new ScopeSelector();
        scope.setScope(Scope.PACKAGE);
        rule.setScope(scope);
        final Generator gen = new Generator();
        gen.setName("pkgInfo");
        gen.setBody(new EmitNode("// package ${packageDecl}"));
        rule.setGenerators(new java.util.ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        // common prefix de.jare is collapsed into the root repo name -> root emits package-info (not module-info)
        assertTrue(artifacts.stream().noneMatch(a -> a.getRelativePath().equals("module-info.java")),
                "collapsed root has a package name, so no module-info: " + artifacts);
        assertTrue(artifacts.stream().anyMatch(a -> a.getRelativePath().equals("de/jare/package-info.java")),
                "root package-info at the collapsed prefix: " + artifacts);
        assertTrue(artifacts.stream().anyMatch(a -> a.getRelativePath().equals("de/jare/demo/package-info.java")), "package-info per repo");
        assertTrue(artifacts.stream().anyMatch(a -> a.getRelativePath().equals("de/jare/other/package-info.java")), "package-info per repo 2");
        final GenArtifact demo = artifact(artifacts, "de/jare/demo/package-info.java");
        assertTrue(demo.getContent().contains("package de.jare.demo;"), "package path includes the collapsed root name");
        assertTrue(demo.getContent().contains("// package de.jare.demo"));
        final GenArtifact rootInfo = artifact(artifacts, "de/jare/package-info.java");
        assertTrue(rootInfo.getContent().contains("package de.jare;"), rootInfo.getContent());
    }

    @Test
    public void modelScopeRunsOnceWithFileNamePattern() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("idx");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.DOC);
        rule.setFileNamePattern("README.md");
        final ScopeSelector scope = new ScopeSelector();
        scope.setScope(Scope.MODEL);
        rule.setScope(scope);
        final Generator gen = new Generator();
        gen.setName("readme");
        gen.setBody(new EmitNode("# ${model.modelName}"));
        rule.setGenerators(new java.util.ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        assertEquals(artifacts.size(), 1);
        assertEquals(artifacts.get(0).getRelativePath(), "README.md");
        assertTrue(artifacts.get(0).getContent().contains("# genTest"));
    }

    @Test
    public void generatorFileNameOverrideEmitsSeparateDocument() {
        final GeneratorSet set = classRuleSet();
        final Generator extra = new Generator();
        extra.setName("testStub");
        extra.setFileName("${simpleName}Test.java");
        extra.setBody(new EmitNode("class ${simpleName}Test {}"));
        set.getRules().get(0).getGenerators().add(extra);

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        assertEquals(artifacts.size(), 4, "2 class files + 2 test stubs: " + artifacts);
        assertTrue(artifact(artifacts, "de/jare/demo/ATest.java").getContent().contains("class ATest {}"));
    }

    @Test
    public void generatorGuardSkipsNonMatchingElements() {
        final GeneratorSet set = classRuleSet();
        final Generator gen = set.getRules().get(0).getGenerators().get(0);
        final PredicateCondition guard = new PredicateCondition();
        guard.setPath("simpleName");
        guard.setCalc("EQ");
        guard.setValue("B");
        gen.setGuard(guard);

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        assertEquals(artifacts.size(), 1, "guard limits to type B: " + artifacts);
        assertTrue(artifacts.get(0).getRelativePath().endsWith("B.java"));
    }

    @Test
    public void refNodeResolvesFragmentsAndDetectsCycles() {
        final GeneratorSet set = classRuleSet();
        final Generator gen = set.getRules().get(0).getGenerators().get(0);
        ((IfNode) gen.getBody()).setElseBody(List.of(new RefNode("frag::1")));

        final GeneratorEngine engine = new GeneratorEngine(Map.of("frag::1", new EmitNode("// fragment")));
        // guard: simpleName EQ "ZZZ" never holds -> else branch with the ref runs
        final PredicateCondition guard = new PredicateCondition();
        guard.setPath("simpleName");
        guard.setCalc("EQ");
        guard.setValue("ZZZ");
        ((IfNode) gen.getBody()).setCondition(guard);

        final List<GenArtifact> artifacts = engine.generate(demoModel(), set);
        assertTrue(artifact(artifacts, "de/jare/demo/A.java").getContent().contains("// fragment"), "ref emitted");

        final GeneratorEngine cyclic = new GeneratorEngine(Map.of("self::1", new RefNode("self::1")));
        final GeneratorSet cycSet = classRuleSet();
        final Generator cycGen = cycSet.getRules().get(0).getGenerators().get(0);
        ((IfNode) cycGen.getBody()).setThenBody(List.of(new RefNode("self::1")));
        ((IfNode) cycGen.getBody()).setCondition(null); // always then
        assertThrows(GenException.class, () -> cyclic.generate(demoModel(), cycSet));

        final GeneratorEngine missing = new GeneratorEngine();
        assertThrows(GenException.class, () -> missing.generate(demoModel(), set));
    }

    @Test
    public void writeIsWholesaleAndDeterministic() throws Exception {
        final File dir = Files.createTempDirectory("genengine").toFile();
        final File stale = new File(dir, "stale/Old.java");
        Files.createDirectories(stale.toPath().getParent());
        Files.writeString(stale.toPath(), "old");

        final GeneratorEngine engine = new GeneratorEngine();
        final List<GenArtifact> artifacts = engine.generate(demoModel(), classRuleSet());
        engine.write(artifacts, dir, "UTF-8", OverwriteMode.WHOLESALE);

        assertFalse(stale.exists(), "WHOLESALE removes stale files");
        final File a = new File(dir, "de/jare/demo/A.java");
        assertTrue(a.isFile(), "artifact written below targetRoot");
        assertTrue(Files.readString(a.toPath()).contains("public class A {"));

        final List<GenArtifact> again = engine.generate(demoModel(), classRuleSet());
        assertEquals(again, artifacts, "generation is deterministic");
    }
}
