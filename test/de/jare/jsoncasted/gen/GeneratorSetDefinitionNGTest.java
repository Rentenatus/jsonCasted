/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.JsonTypeVisibility;
import de.jare.jsoncasted.validation.core.ValidationResult;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the generator meta-model (wjj docs/concepts/generator-as-model.md §9 open item 1):
 * the definition's own model validates cleanly, and a populated {@link GeneratorSet}
 * survives a write/read roundtrip with interface casts (_class), enums and wood links intact.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorSetDefinitionNGTest {

    @Test
    public void definitionModelValidatesCleanly() {
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final ValidationResult<?> result = def.validateDefinition();
        assertFalse(result.hasErrors(), "generator meta-model must have no validation errors: "
                + result.getDiagnostics());
    }

    private static GeneratorSet sampleSet() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("rk-gen");
        set.setImports(List.of("generatorBundle::42"));
        final GeneratorSettings settings = new GeneratorSettings();
        settings.setTargetRoot("gen");
        settings.setHeader(List.of("// (c) 2026 Example Corp", "// Generated — do not edit"));
        settings.setAutoImports(false);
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
        rule.setKind(TemplateKinds.CLASS);
        final ScopeSelector scope = new ScopeSelector();
        scope.setScope(Scope.TYPE);
        scope.setVisibility(JsonTypeVisibility.PUBLIC);
        rule.setScope(scope);

        final Generator gen = new Generator();
        gen.setName("classBody");
        final PredicateCondition guard = new PredicateCondition();
        guard.setPath("type.visibility");
        guard.setCalc("EQ");
        guard.setValue("PUBLIC");
        gen.setGuard(guard);

        final IfNode body = new IfNode();
        body.setCondition(guard);
        body.setThenBody(List.of(new EmitNode("public class ${simpleName} {")));
        final ForEachNode loop = new ForEachNode();
        loop.setPath("fields");
        loop.setBody(List.of(new EmitNode("  // field ${field.name}")));
        final IfNode exprIf = new IfNode();
        final ExprCondition expr = new ExprCondition();
        expr.setExpr("type.visibility == PUBLIC && exists(type.fields)");
        exprIf.setCondition(expr);
        exprIf.setThenBody(List.of(new EmitNode("  // public with fields")));
        body.setThenBody(List.of(new EmitNode("public class ${simpleName} {"), loop, exprIf));
        body.setElseBody(List.of(new RefNode("generatorBundle::42")));
        gen.setBody(body);

        final SetDefNode setDef = new SetDefNode();
        setDef.setName("customSet42");
        setDef.setElementType("de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor");
        setDef.setSource("fields");
        setDef.setOp(SetOp.SQL);
        setDef.setQuery("WHERE required = true");
        rule.setSets(List.of(setDef));
        final ParamDefNode param = new ParamDefNode();
        param.setName("userParam101");
        param.setValue("impl-${Snake(simpleName)}-v1");
        rule.setParams(List.of(param));

        rule.setGenerators(List.of(gen));
        set.setRules(List.of(rule));
        return set;
    }

    @Test
    public void generatorSetSurvivesWriteReadRoundtrip() throws Exception {
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final GeneratorSet set = sampleSet();
        final String json = JsonObjectWriter.writeToString(set, def, def.getRootClass());
        assertTrue(json.contains("\"_class\""), "interface implementors must carry _class tags: " + json);
        assertTrue(json.contains("\"kind\": \"CLASS\""), "rule kind persisted");
        assertTrue(json.contains("\"scopes\": ["), "scope path persisted as list: " + json);
        assertTrue(json.contains("\"TYPE\""), "scope enum persisted");
        assertTrue(json.contains("generatorBundle::42"), "ref link persisted");
        assertTrue(json.contains("\"text\": ["), "emit text is a line array in the JSON");
        assertTrue(json.contains("\"userParam101\""), "user param persisted");
        assertTrue(json.contains("\"customSet42\""), "custom set persisted");

        final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final GeneratorSet back = (GeneratorSet) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());

        assertEquals(back.getName(), "rk-gen");
        assertEquals(back.getImports(), List.of("generatorBundle::42"));
        assertEquals(back.getSettings().getTargetRoot(), "gen");
        assertEquals(back.getSettings().getOverwrite(), OverwriteMode.WHOLESALE);
        assertEquals(back.getSettings().getHeader(), List.of("// (c) 2026 Example Corp", "// Generated — do not edit"));
        assertEquals(back.getSettings().getAutoImports(), Boolean.FALSE);
        assertEquals(back.getSettings().getLlm().getProvider(), "ollama");
        assertEquals(back.getSettings().getLlm().getModel(), "llama3.2");
        assertEquals(back.getSettings().getLlm().getTemperature(), 0.0);
        assertEquals(back.getSettings().getLlm().getMaxTokens(), 512);
        assertEquals(back.getSettings().getLlm().getApiKeyEnv(), "OLLAMA_KEY", "only the env var NAME is persisted, never a secret");
        assertEquals(back.getRules().size(), 1);
        final GeneratorRule rule = back.getRules().get(0);
        assertEquals(rule.getKind(), TemplateKinds.CLASS);
        assertEquals(rule.getScope().getScope(), Scope.TYPE);
        assertEquals(rule.getScope().getVisibility(), JsonTypeVisibility.PUBLIC);
        final Generator gen = rule.getGenerators().get(0);
        assertEquals(gen.getName(), "classBody");
        assertTrue(gen.getGuard() instanceof PredicateCondition, "guard type roundtrip");
        assertEquals(((PredicateCondition) gen.getGuard()).getCalc(), "EQ");
        assertEquals(((PredicateCondition) gen.getGuard()).getValue(), "PUBLIC");
        assertTrue(gen.getBody() instanceof IfNode, "body type roundtrip");
        final IfNode ifNode = (IfNode) gen.getBody();
        assertEquals(ifNode.getThenBody().size(), 3);
        assertTrue(ifNode.getThenBody().get(1) instanceof ForEachNode, "forEach roundtrip");
        assertEquals(((ForEachNode) ifNode.getThenBody().get(1)).getPath(), "fields");
        assertTrue(ifNode.getThenBody().get(2) instanceof IfNode, "nested if roundtrip");
        assertTrue(((IfNode) ifNode.getThenBody().get(2)).getCondition() instanceof ExprCondition, "expr roundtrip");
        assertEquals(((ExprCondition) ((IfNode) ifNode.getThenBody().get(2)).getCondition()).getExpr(),
                "type.visibility == PUBLIC && exists(type.fields)");
        final EmitNode firstEmit = (EmitNode) ifNode.getThenBody().get(0);
        assertEquals(firstEmit.getText(), List.of("public class ${simpleName} {"), "emit lines roundtrip");
        assertTrue(ifNode.getElseBody().get(0) instanceof RefNode, "ref roundtrip");
        assertEquals(((RefNode) ifNode.getElseBody().get(0)).getLink(), "generatorBundle::42");
        assertEquals(rule.getSets().size(), 1, "sets roundtrip");
        assertEquals(rule.getSets().get(0).getName(), "customSet42");
        assertEquals(rule.getSets().get(0).getOp(), SetOp.SQL);
        assertEquals(rule.getSets().get(0).getQuery(), "WHERE required = true");
        assertEquals(rule.getParams().size(), 1, "params roundtrip");
        assertEquals(rule.getParams().get(0).getName(), "userParam101");
        assertEquals(rule.getParams().get(0).getValue(), "impl-${Snake(simpleName)}-v1");
    }
}
