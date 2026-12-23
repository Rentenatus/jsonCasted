/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.EmitNode;
import de.jare.jsoncasted.gen.Generator;
import de.jare.jsoncasted.gen.GeneratorRule;
import de.jare.jsoncasted.gen.GeneratorSet;
import de.jare.jsoncasted.gen.GeneratorSetDefinition;
import de.jare.jsoncasted.gen.IfNode;
import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.gen.TemplateKinds;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the thin facade for "one model + one generator json → artifacts" ({@link GenFacade}) and of
 * {@link GeneratorSets#loadFile}: a model description file is read model-bound (step 1), a single
 * generator document is loaded into a GenIndex (step 2), the engine generates (step 3) and the
 * facade writes the artifacts (step 4, WHOLESALE). No writer suite of its own — the existing
 * {@link GeneratorEngine#write} does the file IO.
 *
 * @author Janusch Rentenatus
 */
public class GenFacadeNGTest {

    public static class Demo {
        public String name;
    }

    private static Path writeDemoModel(Path dir) throws Exception {
        final JsonModel m = new JsonModel("demoModel");
        m.addBasicModel();
        final JsonClass a = m.newJsonReflectIndividually(Demo.class, "de.jare.demo.Demo");
        a.addField("name", m.getJsonClass("String"));
        m.addGenerator("classes", "definition");
        final JsonModelDescriptor d = m.describe();
        final Path modelJson = dir.resolve("demo_model.json");
        d.saveAs(modelJson.toString());
        return modelJson;
    }

    /** One generator document: a single CLASS rule emitting one Definition-style file via fileName override. */
    private static GeneratorSet definitionSet() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("definition");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final Generator gen = new Generator();
        gen.setName("def");
        gen.setFileName("DemoDefinition.java");
        final IfNode root = new IfNode();
        root.setThenBody(List.of(
                new EmitNode("public class ${simpleName}Definition implements de.jare.jsoncasted.io.JsonItemDefinition {"),
                new EmitNode("    // generated from model ${modelName}"),
                new EmitNode("}")));
        gen.setBody(root);
        rule.setGenerators(List.of(gen));
        set.setRules(List.of(rule));
        return set;
    }

    private static Path writeGenFile(Path dir, GeneratorSet set) throws Exception {
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final String json = JsonObjectWriter.writeToString(set, def, def.getRootClass());
        final Path genFile = dir.resolve("definition.json");
        Files.writeString(genFile, json);
        return genFile;
    }

    @Test
    public void loadFileRegistersSetByNameAndFragments() throws Exception {
        final Path dir = Files.createTempDirectory("genfacade-loadfile");
        final Path genFile = writeGenFile(dir, definitionSet());
        final GeneratorSets.GenIndex index = GeneratorSets.loadFile(genFile, "demoBundle");
        assertTrue(index.setsByName().containsKey("definition"), "set by name: " + index.setsByName().keySet());
        assertSame(index.require("definition"), index.setsByName().get("definition"));
        assertThrows(GenException.class, () -> GeneratorSets.loadFile(dir.resolve("missing.json"), null));
    }

    @Test
    public void facadeRunsModelPlusOneGenJsonToWrittenFile() throws Exception {
        final Path dir = Files.createTempDirectory("genfacade-run");
        final Path modelJson = writeDemoModel(dir);
        final Path genFile = writeGenFile(dir, definitionSet());
        final Path out = dir.resolve("src-gen");

        // steps 1-3 without writing
        final List<GenArtifact> artifacts = GenFacade.generate(modelJson, genFile);
        assertEquals(artifacts.size(), 1, "one type -> one artifact: " + artifacts);
        assertTrue(artifacts.get(0).getRelativePath().endsWith("DemoDefinition.java"),
                "fileName override: " + artifacts.get(0).getRelativePath());
        assertEquals(artifacts.get(0).getMode(), OverwriteMode.WHOLESALE, "classes repo decides the mode");
        assertTrue(artifacts.get(0).getContent().contains("class DemoDefinition implements de.jare.jsoncasted.io.JsonItemDefinition"),
                artifacts.get(0).getContent());

        // step 4: write
        final GenRunReport report = GenFacade.run(modelJson, genFile, out);
        assertEquals(report.getFiles().size(), 1);
        assertEquals(report.getFiles().get(0).getStatus(), GenRunReport.Status.OK);
        final Path written = out.resolve(artifacts.get(0).getRelativePath());
        assertTrue(Files.isRegularFile(written), "artifact written: " + written);
        final String content = Files.readString(written);
        assertTrue(content.contains("Generated by jc GeneratorEngine"), "generated header: " + content);
        assertTrue(content.contains("class DemoDefinition implements de.jare.jsoncasted.io.JsonItemDefinition"));
        assertTrue(content.contains("package de.jare.demo;"), "package from repo tree: " + content);
    }
}
