/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import de.jare.jsoncasted.gen.engine.GenArtifact;
import de.jare.jsoncasted.gen.engine.GenException;
import de.jare.jsoncasted.gen.engine.GenSetValidator;
import de.jare.jsoncasted.gen.engine.GeneratorEngine;
import de.jare.jsoncasted.gen.engine.calc.BiStringCalculator;
import de.jare.jsoncasted.gen.engine.calc.CalculatorRegistry;
import de.jare.jsoncasted.gen.engine.calc.LlmBackend;
import de.jare.jsoncasted.gen.engine.calc.LlmCalculator;
import de.jare.jsoncasted.gen.engine.calc.CalculatorSignature;
import de.jare.jsoncasted.gen.engine.calc.SetCalculator;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the calculators (generator-as-model.md §5): default string modifiers with their
 * signature, `${Name(path)}` calls in templates, unknown-name errors, custom sets via SQL and
 * CALC with element-type checks.
 *
 * @author Janusch Rentenatus
 */
public class CalculatorNGTest {

    public static class C {
        public String title;
        public String note;
    }

    private static JsonModelDescriptor demoModel() {
        final JsonModel m = new JsonModel("calcTest");
        m.addBasicModel();
        final JsonClass c = m.newJsonReflectIndividually(C.class, "de.jare.demo.C");
        c.addField("title", m.getJsonClass("String"));
        c.addField("note", m.getJsonClass("String"));
        return m.describe();
    }

    @Test
    public void defaultStringCalculators() {
        final CalculatorRegistry reg = new CalculatorRegistry();
        assertEquals(reg.get("UpperKebab").calculate("steuerSatz"), "SteuerSatz");
        assertEquals(reg.get("UpperKebab").calculate("steuer_satz"), "SteuerSatz");
        assertEquals(reg.get("Snake").calculate("steuerSatz"), "steuer_satz");
        assertEquals(reg.get("UpperSnake").calculate("steuerSatz"), "STEUER_SATZ");
        assertEquals(reg.get("LowerKebab").calculate("steuerSatz"), "steuer-satz");
        assertEquals(reg.get("Camel").calculate("SteuerSatz"), "steuerSatz");
        assertEquals(reg.get("Upper").calculate("steuerSatz"), "STEUERSATZ");
        assertEquals(reg.get("Lower").calculate("SteuerSatz"), "steuersatz");
        assertEquals(reg.get("Capitalize").calculate("steuerSatz"), "Steuersatz");
        assertEquals(reg.get("upperkebab").getSignature(), CalculatorSignature.STRING_TO_STRING, "name lookup is case-insensitive");
    }

    @Test
    public void calculatorCallInTemplate() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("calc");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final Generator gen = new Generator();
        gen.setName("getters");
        final ForEachNode loop = new ForEachNode();
        loop.setPath("fields");
        loop.setBody(List.of(new EmitNode("  public Object get${UpperKebab(field.fieldName)}() { return ${field.fieldName}; }")));
        gen.setBody(loop);
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        final String content = artifacts.get(0).getContent();
        assertTrue(content.contains("public Object getTitle() { return title; }"), content);
        assertTrue(content.contains("public Object getNote() { return note; }"), content);
    }

    @Test
    public void nestedCalculatorCallsEvaluateInsideOut() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("nested");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final Generator gen = new Generator();
        gen.setName("getters");
        final ForEachNode loop = new ForEachNode();
        loop.setPath("fields");
        loop.setBody(List.of(new EmitNode(
                "  // ${Snake(UpperKebab(field.fieldName))} -> ${Upper(Snake(field.fieldName))} -> ${Capitalize(Camel(field.fieldName))}")));
        gen.setBody(loop);
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        final String content = artifacts.get(0).getContent();
        // field "title": Snake(UpperKebab(title)) = snake(Title) = title; Upper(Snake(title)) = TITLE; Capitalize(Camel(title)) = Title
        assertTrue(content.contains("// title -> TITLE -> Title"), content);
        // field "note": same transforms
        assertTrue(content.contains("// note -> NOTE -> Note"), content);
    }

    @Test
    public void userParamsEvaluatedLikeEmitLinesWithNestedCalculators() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("params");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final ParamDefNode p1 = new ParamDefNode();
        p1.setName("userParam101");
        p1.setValue("impl-${Snake(simpleName)}-v1"); // nested calculator + literal text
        final ParamDefNode p2 = new ParamDefNode();
        p2.setName("userParam102");
        p2.setValue("${userParam101}-${UpperKebab(Snake(simpleName))}"); // references earlier param
        rule.setParams(new ArrayList<>(List.of(p1, p2)));
        final Generator gen = new Generator();
        gen.setName("g");
        gen.setBody(new EmitNode("// ${userParam102} | ${userParam101}"));
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        final String content = artifacts.get(0).getContent();
        // simpleName = C -> Snake(C) = c, UpperKebab(c) = C
        assertTrue(content.contains("// impl-c-v1-C | impl-c-v1"), content);
    }

    @Test
    public void userParamNameMustBePlainIdentifier() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("badParam");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final ParamDefNode p = new ParamDefNode();
        p.setName("a.b");
        p.setValue("x");
        rule.setParams(new ArrayList<>(List.of(p)));
        final Generator gen = new Generator();
        gen.setName("g");
        gen.setBody(new EmitNode("x"));
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));
        assertThrows(GenException.class, () -> new GeneratorEngine().generate(demoModel(), set));
    }

    private static GeneratorSet setWith(GeneratorRule rule) {
        final GeneratorSet set = new GeneratorSet();
        set.setName("t");
        rule.setKind(TemplateKinds.CLASS);
        set.setRules(List.of(rule));
        return set;
    }

    private static GeneratorRule ruleWith(Condition condition, String emit) {
        final GeneratorRule rule = new GeneratorRule();
        final Generator gen = new Generator();
        gen.setName("g");
        final IfNode ifNode = new IfNode();
        ifNode.setCondition(condition);
        ifNode.setThenBody(List.of(new EmitNode(emit)));
        gen.setBody(ifNode);
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        return rule;
    }

    private static PredicateCondition pred(String path, String calc, String value) {
        final PredicateCondition p = new PredicateCondition();
        p.setPath(path);
        p.setCalc(calc);
        p.setValue(value);
        return p;
    }

    private static String run(GeneratorSet set) {
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        return artifacts.isEmpty() ? "" : artifacts.get(0).getContent();
    }

    @Test
    public void predicateStringCompare() {
        // simpleName of de.jare.demo.C is "C"
        assertTrue(run(setWith(ruleWith(pred("simpleName", "EQ", "C"), "// hit"))).contains("// hit"));
        assertEquals(run(setWith(ruleWith(pred("simpleName", "EQ", "ZZZ"), "// hit"))), "");
        assertTrue(run(setWith(ruleWith(pred("simpleName", "MATCHES", "[A-Z]"), "// hit"))).contains("// hit"));
    }

    @Test
    public void numericSignatureDiffersFromLexicographic() {
        // userParam101 = "9": lexicographic "9" > "10" is TRUE, numeric 9 > 10 is FALSE
        final GeneratorRule rule = ruleWith(pred("userParam101", "GT", "10"), "// lex-gt");
        final ParamDefNode p = new ParamDefNode();
        p.setName("userParam101");
        p.setValue("9");
        rule.setParams(new ArrayList<>(List.of(p)));
        assertTrue(run(setWith(rule)).contains("// lex-gt"), "STR_STR GT is lexicographic");

        final GeneratorRule ruleNum = ruleWith(pred("userParam101", "GT_NUM", "10"), "// num-gt");
        ruleNum.setParams(new ArrayList<>(List.of(p)));
        assertEquals(run(setWith(ruleNum)), "", "STR_NUM GT_NUM is numeric: 9 > 10 false");

        final GeneratorRule ruleEq = ruleWith(pred("userParam101", "EQ_NUM", "9.0"), "// num-eq");
        ruleEq.setParams(new ArrayList<>(List.of(p)));
        assertTrue(run(setWith(ruleEq)).contains("// num-eq"), "EQ_NUM: 9 == 9.0");
    }

    @Test
    public void existsPredicateUsesResolver() {
        assertTrue(run(setWith(ruleWith(pred("type", "EXISTS", null), "// hit"))).contains("// hit"));
        assertEquals(run(setWith(ruleWith(pred("noSuchPath", "EXISTS", null), "// hit"))), "");
    }

    @Test
    public void exprSugarCompilesToCanonicalTree() {
        final ExprCondition expr = new ExprCondition();
        expr.setExpr("simpleName == 'C' && !(exists(noSuchPath) || simpleName == 'ZZZ')");
        assertTrue(run(setWith(ruleWith(expr, "// hit"))).contains("// hit"));

        final ExprCondition expr2 = new ExprCondition();
        expr2.setExpr("simpleName == 'ZZZ' || exists(type)");
        assertTrue(run(setWith(ruleWith(expr2, "// hit"))).contains("// hit"));

        final ExprCondition exprNum = new ExprCondition();
        exprNum.setExpr("userParam101 > 10"); // numeric literal -> GT_NUM
        final GeneratorRule rule = ruleWith(exprNum, "// num");
        final ParamDefNode p = new ParamDefNode();
        p.setName("userParam101");
        p.setValue("9");
        rule.setParams(new ArrayList<>(List.of(p)));
        assertEquals(run(setWith(rule)), "", "9 > 10 numerically false");

        final ExprCondition exprLex = new ExprCondition();
        exprLex.setExpr("userParam101 > '10'"); // string literal -> lexicographic GT
        final GeneratorRule ruleLex = ruleWith(exprLex, "// lex");
        ruleLex.setParams(new ArrayList<>(List.of(p)));
        assertTrue(run(setWith(ruleLex)).contains("// lex"), "'9' > '10' lexicographically true");
    }

    @Test
    public void exprNullLiteralMapsToExists() {
        final ExprCondition e1 = new ExprCondition();
        e1.setExpr("noSuchPath == null");
        assertTrue(run(setWith(ruleWith(e1, "// hit"))).contains("// hit"));
        final ExprCondition e2 = new ExprCondition();
        e2.setExpr("type != null");
        assertTrue(run(setWith(ruleWith(e2, "// hit"))).contains("// hit"));
        final ExprCondition e3 = new ExprCondition();
        e3.setExpr("type == null");
        assertEquals(run(setWith(ruleWith(e3, "// hit"))), "");
    }

    @Test
    public void unknownOrWrongSignatureBoolCalcFails() {
        assertThrows(GenException.class, () -> run(setWith(ruleWith(pred("simpleName", "NOPE", "C"), "x"))));
        // UpperKebab is a STRING_TO_STRING calculator, not a bool one
        assertThrows(GenException.class, () -> run(setWith(ruleWith(pred("simpleName", "UpperKebab", "C"), "x"))));
        final ExprCondition bad = new ExprCondition();
        bad.setExpr("simpleName ==");
        assertThrows(GenException.class, () -> run(setWith(ruleWith(bad, "x"))));
    }

    @Test
    public void nowAndTodayFormatWithPatternAndZone() {
        final GeneratorRule rule = new GeneratorRule();
        final Generator gen = new Generator();
        gen.setName("g");
        gen.setBody(new EmitNode("${today('yyyy')} ${now('yyyy-MM-dd')} ${now('HH:mm|Europe/Berlin')} ${now(p)}"));
        final ParamDefNode p = new ParamDefNode();
        p.setName("p");
        p.setValue("dd.MM.yyyy");
        rule.setParams(new ArrayList<>(List.of(p)));
        rule.setGenerators(new ArrayList<>(List.of(gen)));

        final String content = run(setWith(rule));
        final String line = content.lines().filter(l -> !l.isBlank()).reduce((a, b) -> b).orElse("");
        final String[] parts = line.trim().split(" ");
        assertEquals(parts[0], String.valueOf(java.time.LocalDate.now().getYear()), content);
        assertTrue(parts[1].matches("\\d{4}-\\d{2}-\\d{2}"), content);
        assertTrue(parts[2].matches("\\d{2}:\\d{2}"), content);
        assertTrue(parts[3].matches("\\d{2}\\.\\d{2}\\.\\d{4}"), content);

        // system default zone must also work
        final CalculatorRegistry reg = new CalculatorRegistry();
        assertTrue(String.valueOf(reg.get("now").calculate("yyyy")).matches("\\d{4}"));
        assertTrue(String.valueOf(reg.get("today").calculate("yyyy-MM-dd")).matches("\\d{4}-\\d{2}-\\d{2}"));
        // invalid pattern / zone fail loudly
        assertThrows(GenException.class, () -> reg.get("now").calculate("not a pattern ###"));
        assertThrows(GenException.class, () -> reg.get("now").calculate("yyyy|No/Such_Zone"));
    }

    @Test
    public void multiArgPlaceholderCallsBiStringCalculator() {
        final CalculatorRegistry reg = new CalculatorRegistry();
        reg.registerBiStringCalculator(new BiStringCalculator() {
            @Override
            public String getName() {
                return "Pair";
            }

            @Override
            public CalculatorSignature getSignature() {
                return CalculatorSignature.STR_STR_TO_STR;
            }

            @Override
            public String calculate(String first, String second) {
                return first + "|" + second;
            }
        });
        final GeneratorEngine engine = new GeneratorEngine(Map.of(), reg);
        final GeneratorRule rule = new GeneratorRule();
        final Generator gen = new Generator();
        gen.setName("g");
        // two args: quoted literal + nested calculator call
        gen.setBody(new EmitNode("${Pair('sys-', UpperKebab(simpleName))}"));
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        final List<GenArtifact> artifacts = engine.generate(demoModel(), setWith(rule));
        final String content = artifacts.get(0).getContent();
        assertTrue(content.contains("sys-|C"), content);
        // wrong arity fails loudly
        final GeneratorRule bad = new GeneratorRule();
        final Generator badGen = new Generator();
        badGen.setName("g");
        badGen.setBody(new EmitNode("${Pair('a')}"));
        bad.setGenerators(new ArrayList<>(List.of(badGen)));
        assertThrows(GenException.class, () -> engine.generate(demoModel(), setWith(bad)));
    }

    private static GeneratorSet docSetWithLlm(String emitLine) {
        final GeneratorSet set = new GeneratorSet();
        set.setName("llm");
        final GeneratorSettings settings = new GeneratorSettings();
        final LlmConfig llm = new LlmConfig();
        llm.setProvider("ollama");
        llm.setEndpoint("http://localhost:11434");
        llm.setModel("testmodel");
        settings.setLlm(llm);
        set.setSettings(settings);
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.DOC);
        rule.setFileNamePattern("OUT.md");
        final ScopeSelector scope = new ScopeSelector();
        scope.setScope(Scope.MODEL);
        rule.setScope(scope);
        final ParamDefNode p = new ParamDefNode();
        p.setName("userParam88");
        p.setValue("TOC-MATERIAL");
        rule.setParams(new ArrayList<>(List.of(p)));
        final Generator gen = new Generator();
        gen.setName("g");
        gen.setBody(new EmitNode(emitLine));
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));
        return set;
    }

    @Test
    public void llmCalculatorCallsBackendWithSystemAndUserPrompt() {
        final GeneratorEngine engine = new GeneratorEngine();
        final LlmCalculator llm = (LlmCalculator) engine.getCalculators().getBiStringCalculator("LLM");
        final String[] seen = new String[2];
        llm.setBackend((cfg, sys, user) -> {
            seen[0] = sys;
            seen[1] = user;
            return "GENERATED(" + cfg.getModel() + "):" + user;
        });
        final List<GenArtifact> artifacts = engine.generate(demoModel(),
                docSetWithLlm("${LLM('system prompt', userParam88)}"));
        assertEquals(artifacts.size(), 1);
        assertTrue(artifacts.get(0).getContent().contains("GENERATED(testmodel):TOC-MATERIAL"),
                artifacts.get(0).getContent());
        assertEquals(seen[0], "system prompt", "first operand = system prompt");
        assertEquals(seen[1], "TOC-MATERIAL", "second operand = user prompt (the collected doc)");
    }

    @Test
    public void llmInCodeKindIsRejectedAndLlmWithoutConfigFails() {
        // LLM in a CLASS rule -> GenException (DOC-only guard)
        final GeneratorSet classSet = docSetWithLlm("${LLM('a', 'b')}");
        classSet.getRules().get(0).setKind(TemplateKinds.CLASS);
        assertThrows(GenException.class, () -> new GeneratorEngine().generate(demoModel(), classSet));
        // allowLlm=true lifts the guard (config present here, backend would be called)
        final GeneratorSet allowed = docSetWithLlm("${LLM('a', 'b')}");
        allowed.getRules().get(0).setKind(TemplateKinds.CLASS);
        allowed.getRules().get(0).getGenerators().get(0).setAllowLlm(true);
        final GeneratorEngine engine = new GeneratorEngine();
        ((LlmCalculator) engine.getCalculators().getBiStringCalculator("LLM"))
                .setBackend((cfg, s, u) -> "ok");
        assertEquals(engine.generate(demoModel(), allowed).size(), 1);
        // DOC kind but no settings.llm -> GenException
        final GeneratorSet noCfg = docSetWithLlm("${LLM('a', 'b')}");
        noCfg.setSettings(null);
        assertThrows(GenException.class, () -> new GeneratorEngine().generate(demoModel(), noCfg));
    }

    @Test
    public void validatorChecksPlaceholdersAndLlmRules() {
        // LLM in CLASS without allowLlm + LLM without settings.llm + unknown calc + wrong arity
        final GeneratorSet bad = docSetWithLlm("${LLM('a','b')} ${NoSuch('x')} ${UpperKebab('a','b')}");
        bad.getRules().get(0).setKind(TemplateKinds.CLASS);
        bad.setSettings(null);
        final List<String> problems = GenSetValidator.validate(bad);
        assertTrue(problems.stream().anyMatch(p -> p.contains("only allowed for kind DOC")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("settings.llm is not configured")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("unknown calculator 'NoSuch'")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("takes 1 argument, got 2")), problems.toString());
        // a clean DOC set with llm config has no findings
        assertTrue(GenSetValidator.validate(docSetWithLlm("${LLM('a','b')}")).isEmpty());
    }

    @Test
    public void llmBackendDefaultAvailabilityIsTrue() {
        // the default LlmBackend.isAvailable answers true without a live probe
        assertTrue(new LlmBackend() {
            @Override
            public String generate(LlmConfig config, String systemPrompt, String userPrompt) {
                return "";
            }
        }.isAvailable(null));
    }

    @Test
    public void genSetValidatorReportsEditTimeProblems() {
        final GeneratorRule rule = ruleWith(pred("simpleName", "NOPE", "C"), "x");
        final ExprCondition badExpr = new ExprCondition();
        badExpr.setExpr("simpleName ==");
        final GeneratorRule badExprRule = ruleWith(badExpr, "x");
        final GeneratorSet ok = setWith(ruleWith(pred("simpleName", "EQ", "C"), "x"));
        assertTrue(GenSetValidator.validate(ok).isEmpty(), "valid set has no findings");

        final GeneratorSet bad = new GeneratorSet();
        bad.setName("bad");
        bad.setRules(List.of(rule, badExprRule));
        final List<String> problems = GenSetValidator.validate(bad);
        assertEquals(problems.size(), 2, problems.toString());
        assertTrue(problems.get(0).contains("unknown bool calculator 'NOPE'"), problems.toString());
        assertTrue(problems.get(1).contains("expr syntax error"), problems.toString());
    }

    @Test
    public void unknownCalculatorFails() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("bad");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final Generator gen = new Generator();
        gen.setName("g");
        gen.setBody(new EmitNode("${NoSuchCalc(simpleName)}"));
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));
        assertThrows(GenException.class, () -> new GeneratorEngine().generate(demoModel(), set));
    }

    @Test
    public void customSetViaSqlFiltersFields() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("sets");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);

        final SetDefNode def = new SetDefNode();
        def.setName("titled");
        def.setElementType(JsonFieldDescriptor.class.getTypeName());
        def.setSource("fields");
        def.setOp(SetOp.SQL);
        def.setQuery("WHERE fieldName = 'title'");
        rule.setSets(new ArrayList<>(List.of(def)));

        final Generator gen = new Generator();
        gen.setName("g");
        final ForEachNode loop = new ForEachNode();
        loop.setPath("titled"); // custom set name, not a built-in collection
        loop.setBody(List.of(new EmitNode("// ${field.fieldName} (${fieldType})")));
        gen.setBody(loop);
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine().generate(demoModel(), set);
        final String content = artifacts.get(0).getContent();
        assertTrue(content.contains("// title ("), "only the title field survives the SQL set: " + content);
        assertFalse(content.contains("// note"), content);
    }

    @Test
    public void customSetViaCalcAndTypeMismatch() {
        // CALC op with a registered set calculator
        final CalculatorRegistry reg = new CalculatorRegistry();
        reg.registerSetCalculator(new SetCalculator() {
            @Override public String getName() { return "DUP"; }
            @Override public String getInType() { return "*"; }
            @Override public String getOutType() { return "*"; }
            @Override public List<?> apply(List<?> input, String query) {
                final List<Object> out = new ArrayList<>(input);
                out.addAll(input);
                return out;
            }
        });

        final GeneratorSet set = new GeneratorSet();
        set.setName("calcset");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final SetDefNode def = new SetDefNode();
        def.setName("doubled");
        def.setElementType(JsonFieldDescriptor.class.getTypeName());
        def.setSource("fields");
        def.setOp(SetOp.CALC);
        def.setQuery("DUP");
        rule.setSets(new ArrayList<>(List.of(def)));
        final Generator gen = new Generator();
        gen.setName("g");
        final ForEachNode loop = new ForEachNode();
        loop.setPath("doubled");
        loop.setBody(List.of(new EmitNode("// ${field.fieldName}")));
        gen.setBody(loop);
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));

        final List<GenArtifact> artifacts = new GeneratorEngine(Map.of(), reg).generate(demoModel(), set);
        final String content = artifacts.get(0).getContent();
        assertEquals(content.split("// title", -1).length - 1, 2, "DUP doubled the set: " + content);

        // type mismatch: elementType String but items are JsonFieldDescriptor
        def.setElementType("java.lang.String");
        assertThrows(GenException.class, () -> new GeneratorEngine().generate(demoModel(), set));
    }

    @Test
    public void sqlSignatureIsDistinctFromCalcSignature() {
        final CalculatorRegistry reg = new CalculatorRegistry();
        assertEquals(reg.getSetCalculator("SQL").getSignature(), CalculatorSignature.SQL_SET_TO_SET,
                "SQL carries the query signature SQL_SET_TO_SET");

        // a SQL-signature calculator must not be used via op=CALC (which requires SET_TO_SET)
        assertEquals(reg.getSetCalculator("SQL").getSignature(), CalculatorSignature.SQL_SET_TO_SET);
        final GeneratorSet set = new GeneratorSet();
        set.setName("sig");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final SetDefNode def = new SetDefNode();
        def.setName("s");
        def.setElementType(JsonFieldDescriptor.class.getTypeName());
        def.setSource("fields");
        def.setOp(SetOp.CALC);
        def.setQuery("SQL"); // SQL calculator (SQL_SET_TO_SET) used via op CALC (requires SET_TO_SET)
        rule.setSets(new ArrayList<>(List.of(def)));
        final Generator gen = new Generator();
        gen.setName("g");
        final ForEachNode loop = new ForEachNode();
        loop.setPath("s");
        loop.setBody(List.of(new EmitNode("// ${field.fieldName}")));
        gen.setBody(loop);
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));
        assertThrows(GenException.class, () -> new GeneratorEngine(Map.of(), reg).generate(demoModel(), set));
    }
}
