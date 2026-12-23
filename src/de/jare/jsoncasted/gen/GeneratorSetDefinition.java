/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.io.JsonWoodIdLevel;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.JsonTypeVisibility;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.item.JsonInter;

/**
 * Bootstrap definition of the generator meta-model (wjj docs/concepts/generator-as-model.md §9,
 * open item 1): the {@link JsonModel} behind a generator JSON, so generator documents are typed,
 * validated and edited in wjj like any other model instance. Root is {@link GeneratorSet}.
 *
 * <p>Wood id level NECESSARY: cross-document references (imports, RefNode links) use the
 * {@code _woodLink} mechanism. Casting ALWAYS_CLASS_DEF: the template-node and condition trees are
 * interface hierarchies and need {@code _class} tags.</p>
 *
 * @author Janusch Rentenatus
 */
public class GeneratorSetDefinition implements JsonItemDefinition {

    public static final GeneratorSetDefinition INSTANCE = new GeneratorSetDefinition();

    public static GeneratorSetDefinition getInstance() {
        return INSTANCE;
    }

    private final JsonModel model;
    private final JsonClass root;

    public GeneratorSetDefinition() {
        model = new JsonModel("GeneratorModel");
        model.addBasicModel();

        final JsonClass asString = model.getJsonClass("String");
        final JsonClass asBoolean = model.getJsonClass("Boolean");
        final JsonClass asDouble = model.getJsonClass("Double");
        final JsonClass asInt = model.getJsonClass("Integer");
        final JsonClass scopeEnum = model.newJsonEnumByName(Scope.class, Scope.VALUES);
        final JsonClass overwriteEnum = model.newJsonEnumByName(OverwriteMode.class, OverwriteMode.VALUES);
        final JsonClass setOpEnum = model.newJsonEnumByName(SetOp.class, SetOp.VALUES);
        final JsonClass sortModeEnum = model.newJsonEnumByName(SortMode.class, SortMode.VALUES);
        final JsonClass traversalEnum = model.newJsonEnumByName(DepTraversal.class, DepTraversal.VALUES);
        final JsonClass onCycleEnum = model.newJsonEnumByName(OnCycle.class, OnCycle.VALUES);
        final JsonClass visibilityEnum = model.newJsonEnumByName(JsonTypeVisibility.class, JsonTypeVisibility.VALUES);

        // ---- template node implementors (self-typed fields are added after the interface exists) ----
        final JsonClass emitNode = model.newJsonReflect(EmitNode.class, true);
        emitNode.addField("text", asString, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("Literal lines emitted into the artifact, joined with newline."));
        emitNode.addAnnotation(JsonAnnotation.editString("emit ${text}"));

        final JsonClass forEachNode = model.newJsonReflect(ForEachNode.class, true);
        forEachNode.addField("path", asString, "getPath", "setPath").addAnnotation(JsonAnnotation.doc("Context path iterated by the inner loop: fields, constructorParams, enumLiterals, supertypes…"));
        forEachNode.addAnnotation(JsonAnnotation.editString("for ${path}"));

        final JsonClass ifNode = model.newJsonReflect(IfNode.class, true);
        ifNode.addAnnotation(JsonAnnotation.editString("if"));

        final JsonClass refNode = model.newJsonReflect(RefNode.class, true);
        refNode.addField("link", asString, "getLink", "setLink").addAnnotation(JsonAnnotation.doc("Wood link target of a reusable fragment, e.g. generatorBundle::42."));
        refNode.addAnnotation(JsonAnnotation.editString("ref ${link}"));

        final JsonInter templateNode = model.newJsonInterface(TemplateNode.class, emitNode, forEachNode, ifNode, refNode);
        // self-typed fields, now that the interface exists
        forEachNode.addField("body", templateNode, JsonCollectionType.LIST);

        // ---- condition implementors: boolean combinators + predicate/expr leaves ----
        final JsonClass andCond = model.newJsonReflect(AndCondition.class, true);
        final JsonClass orCond = model.newJsonReflect(OrCondition.class, true);
        final JsonClass notCond = model.newJsonReflect(NotCondition.class, true);
        final JsonClass predicateCond = model.newJsonReflect(PredicateCondition.class, true)
                .withSkippingNulls(true);
        predicateCond.addField("path", asString, "getPath", "setPath").addAnnotation(JsonAnnotation.doc("Context path, e.g. type.visibility, fields.size, userParam101."));
        predicateCond.addField("calc", asString, "getCalc", "setCalc").addAnnotation(JsonAnnotation.doc("Name of a registered bool calculator (whitebox): EQ/NE/LT/LE/GT/GE/MATCHES/CONTAINS (STR_STR_TO_BOOL, lexicographic), the *_NUM variants (STR_NUM_TO_BOOL, numeric), EXISTS (STR_TO_BOOL), EXPR (STRING_TO_BOOL)."));
        predicateCond.addField("value", asString, "getValue", "setValue").addAnnotation(JsonAnnotation.doc("Literal compared value (not needed for EXISTS)."));
        predicateCond.addAnnotation(JsonAnnotation.editString("${path} ${calc} ${value}"));
        final JsonClass exprCond = model.newJsonReflect(ExprCondition.class, true)
                .withSkippingNulls(true);
        exprCond.addField("expr", asString, "getExpr", "setExpr").addAnnotation(JsonAnnotation.doc("Expression sugar compiled by the EXPR calculator, e.g. \"type.visibility == PUBLIC && exists(type.fields)\"; ops == != < <= > >= matches contains, literals 'str'/number/true/false/null/enum, exists(path), not/and/or, parens."));
        exprCond.addAnnotation(JsonAnnotation.editString("expr ${expr}"));

        final JsonInter condition = model.newJsonInterface(Condition.class, andCond, orCond, notCond, predicateCond, exprCond);
        andCond.addField("operands", condition, JsonCollectionType.LIST);
        orCond.addField("operands", condition, JsonCollectionType.LIST);
        notCond.addField("operand", condition);
        ifNode.addField("condition", condition);
        ifNode.addField("thenBody", templateNode, JsonCollectionType.LIST);
        ifNode.addField("elseBody", templateNode, JsonCollectionType.LIST);

        // ---- rule level ----
        final JsonClass scopeSelector = model.newJsonReflect(ScopeSelector.class, true)
                .withSkippingNulls(true);
        scopeSelector.addField("scopes", scopeEnum, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("Scope path of the outer loop, e.g. [REPO, TYPE]: iterate repo nodes, then per repo only the types hosted in that repo. Empty = [TYPE] (all own types, default). MODEL once per set, PACKAGE per repo node (package-info/module-info artifacts), REPO as grouping frame. MODEL/TYPE must be last in the path."));
        scopeSelector.addField(JsonTerms.TERM_VISIBILITY, visibilityEnum).addAnnotation(JsonAnnotation.doc("Optional filter: only types with this visibility, e.g. PUBLIC."));
        scopeSelector.addField("enumOnly", asBoolean, "isEnumOnly", "setEnumOnly").addAnnotation(JsonAnnotation.doc("Optional filter: only enum types (non-empty permittedValues)."));
        scopeSelector.addField("namePattern", asString).addAnnotation(JsonAnnotation.doc("Optional regex/glob on the simple name."));
        scopeSelector.addField("packagePattern", asString).addAnnotation(JsonAnnotation.doc("Optional: only types under matching repo paths, e.g. de.jare.musterrk.**"));
        scopeSelector.addField("rootOnly", asBoolean, "isRootOnly", "setRootOnly").addAnnotation(JsonAnnotation.doc("Optional: only the descriptor root type."));

        final JsonClass generator = model.newJsonReflect(Generator.class, true)
                .withSkippingNulls(true);
        generator.addField(JsonTerms.TERM_NAME, asString, "getName", "setName").addAnnotation(JsonAnnotation.doc("Generator name; a project document may override a bundle generator with the same (kind, name)."));
        generator.addField("guard", condition).addAnnotation(JsonAnnotation.doc("Fine-grained guard within one (type, kind), e.g. per field."));
        generator.addField(JsonTerms.TERM_FILE_NAME, asString).addAnnotation(JsonAnnotation.doc("Optional override: emit a separate file instead of a section. Special target 'param:<name>' (e.g. param:userParam88) opens an internal document — the output is appended to the context variable <name>, so later generators can use it as ${name} (e.g. collect a table of contents and feed it to the LLM calculator as prompt)."));
        generator.addField("allowLlm", asBoolean, "getAllowLlm", "setAllowLlm").addAnnotation(JsonAnnotation.doc("Explicit opt-in for the LLM calculator outside kind=DOC. Default: LLM is only allowed for DOC artifacts (non-deterministic output must not enter code)."));
        generator.addField("body", templateNode).addAnnotation(JsonAnnotation.doc("Template tree: Emit | ForEach | If | Ref."));
        generator.addAnnotation(JsonAnnotation.editString("generator ${name}"));

        final JsonClass setDef = model.newJsonReflect(SetDefNode.class, true)
                .withSkippingNulls(true);
        setDef.addField(JsonTerms.TERM_NAME, asString, "getName", "setName").addAnnotation(JsonAnnotation.doc("Custom set name, iterable in ForEach paths, e.g. customSet42."));
        setDef.addField("elementType", asString, "getElementType", "setElementType").addAnnotation(JsonAnnotation.doc("Element type T of the Set<T>: FQN of a described type or a descriptor class name (e.g. JsonFieldDescriptor for fields)."));
        setDef.addField("source", asString, "getSource", "setSource").addAnnotation(JsonAnnotation.doc("Source set path, e.g. fields or another custom set."));
        setDef.addField("op", setOpEnum, "getOp", "setOp").addAnnotation(JsonAnnotation.doc("CALC = registered set calculator, SQL = WHERE clause."));
        setDef.addField("query", asString, "getQuery", "setQuery").addAnnotation(JsonAnnotation.doc("CALC: calculator name; SQL: WHERE <terms>, terms: path op literal [AND …]. DEPSORT: unused."));
        setDef.addField("searchGetter", asString, "getSearchGetter", "setSearchGetter").addAnnotation(JsonAnnotation.doc("DEPSORT: nested bean path naming each element, e.g. typeName or meta.typeName; optional index suffix [0]/[-1] (last). Blank = the element itself is the key. Must resolve unambiguously (no implicit collection iteration)."));
        setDef.addField("dependencies", asString, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("DEPSORT: dependency dot-paths, e.g. [\"fields.typeName\", \"constructorParams.typeName\"]; intermediate collections are iterated, entries additive; names outside the set are dropped."));
        setDef.addField("sortMode", sortModeEnum, "getSortMode", "setSortMode").addAnnotation(JsonAnnotation.doc("DEPSORT: ASC (default) = independent elements (subtree depth 0) first, DESC = deepest first; siblings are ordered by depth."));
        setDef.addField("traversal", traversalEnum, "getTraversal", "setTraversal").addAnnotation(JsonAnnotation.doc("DEPSORT: POST (default) emits a node after its dependencies, PRE before them."));
        setDef.addField("onCycle", onCycleEnum, "getOnCycle", "setOnCycle").addAnnotation(JsonAnnotation.doc("DEPSORT: ERROR (default) fails on a dependency cycle, IGNORE cuts the closing edge with a warning."));
        setDef.addAnnotation(JsonAnnotation.editString("set ${name}"));

        final JsonClass paramDef = model.newJsonReflect(ParamDefNode.class, true)
                .withSkippingNulls(true);
        paramDef.addField(JsonTerms.TERM_NAME, asString, "getName", "setName").addAnnotation(JsonAnnotation.doc("Parameter name (a plain identifier, e.g. userParam101); the evaluated value is bound as context variable ${name}."));
        paramDef.addField("value", asString, "getValue", "setValue").addAnnotation(JsonAnnotation.doc("Template string evaluated like an Emit line: literal text + ${...} placeholders, nested calculator calls allowed, e.g. \"get${UpperKebab(Snake(simpleName))}\"."));
        paramDef.addAnnotation(JsonAnnotation.editString("${name} = ${value}"));

        final JsonClass rule = model.newJsonReflect(GeneratorRule.class, true)
                .withSkippingNulls(true);
        rule.addField(JsonTerms.TERM_KIND, asString, "getKind", "setKind").addAnnotation(JsonAnnotation.doc("Artifact kind switch: CLASS, INTERFACE, IMPL, DELEGATE, BUILDER, TEST, SCHEMA, DOC or custom string."));
        rule.addField("scope", scopeSelector);
        rule.addField("fileNamePattern", asString).addAnnotation(JsonAnnotation.doc("Optional file name pattern for custom kinds, e.g. {simpleName}Test.java."));
        rule.addField("sets", setDef, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("Custom sets of this rule, evaluated before the generators run; ForEach may iterate them."));
        rule.addField(JsonTerms.TERM_PARAMS, paramDef, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("User parameters of this rule (userParam101 = \"...\"), evaluated in order after the sets; each value is a template string and the result is bound as ${name}."));
        rule.addField(JsonTerms.TERM_GENERATORS, generator, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("1..n generators in explicit order; the file is the concatenation of all contributions."));
        rule.addAnnotation(JsonAnnotation.editString("rule ${kind}"));

        final JsonClass llmConfig = model.newJsonReflect(LlmConfig.class, true)
                .withSkippingNulls(true);
        llmConfig.addField("provider", asString, "getProvider", "setProvider").addAnnotation(JsonAnnotation.doc("Name of a code-side registered LLM provider (whitebox), e.g. ollama."));
        llmConfig.addField("endpoint", asString, "getEndpoint", "setEndpoint").addAnnotation(JsonAnnotation.doc("Provider endpoint, e.g. http://localhost:11434."));
        llmConfig.addField("model", asString, "getModel", "setModel").addAnnotation(JsonAnnotation.doc("Model name, e.g. llama3.2 — pinned for reproducibility."));
        llmConfig.addField("temperature", asDouble, "getTemperature", "setTemperature").addAnnotation(JsonAnnotation.doc("Sampling temperature; 0 for maximum stability (still not bitwise-deterministic on hosted APIs)."));
        llmConfig.addField("maxTokens", asInt, "getMaxTokens", "setMaxTokens");
        llmConfig.addField("apiKeyEnv", asString, "getApiKeyEnv", "setApiKeyEnv").addAnnotation(JsonAnnotation.doc("Name of the environment variable holding the API key — the key itself never lands in JSON."));

        final JsonClass settings = model.newJsonReflect(GeneratorSettings.class, true)
                .withSkippingNulls(true);
        settings.addField("targetRoot", asString, "getTargetRoot", "setTargetRoot").addAnnotation(JsonAnnotation.doc("Output root, default src-gen/; in a wjj project the gen partition."));
        settings.addField("encoding", asString, "getEncoding", "setEncoding");
        settings.addField("overwrite", overwriteEnum, "getOverwrite", "setOverwrite").addAnnotation(JsonAnnotation.doc("WHOLESALE: deterministic overwrite, no merge, no user-code blocks."));
        settings.addField("header", asString, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("Header lines of every generated file (joined with newline); may carry license text and the AI-generated label. Empty list = no header."));
        settings.addField("autoImports", asBoolean, "getAutoImports", "setAutoImports").addAnnotation(JsonAnnotation.doc("Import side channel on/off (default true): resolved FQNs of other own types in other packages become import statements."));
        settings.addField("llm", llmConfig).addAnnotation(JsonAnnotation.doc("LLM configuration for the LLM calculator (STR_STR_TO_STR: system prompt + user prompt). Null = LLM not configured; using ${LLM(...)} without it is an error."));
        settings.addField("agentMerge", asBoolean, "getAgentMerge", "setAgentMerge").addAnnotation(JsonAnnotation.doc("Phase-2 agent merge (default false): OPEN conflicts of the MERGE three-way merge are resolved by a code-side registered MergeAgent (e.g. the harness loop merge) instead of the deterministic KEEP_USER. Crash regions (ErrorNode) stay pinned to the user version."));

        root = model.newJsonReflect(GeneratorSet.class, true)
                .withSkippingNulls(true);
        root.addField(JsonTerms.TERM_NAME, asString, "getName", "setName");
        root.addField(JsonTerms.TERM_IMPORTS, asString, JsonCollectionType.LIST).addAnnotation(JsonAnnotation.doc("Wood link targets of other generator documents/bundles (overridable)."));
        root.addField("settings", settings);
        root.addField("rules", rule, JsonCollectionType.LIST);
        root.addAnnotation(JsonAnnotation.doc("Root document of a generator JSON."));
        root.addAnnotation(JsonAnnotation.editString("generator set ${name}"));

        model.setRootNodeCast(root.getcName());
    }

    @Override
    public JsonModel getModel() {
        return model;
    }

    public JsonClass getGeneratorSetRoot() {
        return root;
    }

    @Override
    public JsonCastingLevel getCastingLevel() {
        return JsonCastingLevel.ALWAYS_CLASS_DEF;
    }

    @Override
    public JsonWoodIdLevel getWoodIdLevel() {
        return JsonWoodIdLevel.NECESSARY;
    }
}
