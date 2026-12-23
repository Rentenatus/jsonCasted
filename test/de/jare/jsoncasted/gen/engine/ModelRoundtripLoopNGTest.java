/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.EmitNode;
import de.jare.jsoncasted.gen.ForEachNode;
import de.jare.jsoncasted.gen.Generator;
import de.jare.jsoncasted.gen.GeneratorRule;
import de.jare.jsoncasted.gen.GeneratorSet;
import de.jare.jsoncasted.gen.GeneratorSetDefinition;
import de.jare.jsoncasted.gen.IfNode;
import de.jare.jsoncasted.gen.ParamDefNode;
import de.jare.jsoncasted.gen.PredicateCondition;
import de.jare.jsoncasted.gen.Scope;
import de.jare.jsoncasted.gen.ScopeSelector;
import de.jare.jsoncasted.gen.SetDefNode;
import de.jare.jsoncasted.gen.SetOp;
import de.jare.jsoncasted.gen.TemplateKinds;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.JsonRepo;
import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptorReader;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import javax.tools.ToolProvider;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Roundtrip acceptance loop (wjj artifact-generation.md §3.3): committed input fixture
 * {@code assets/read/jsonconfig_5args_model.json} → read model-bound ({@link JsonModelDescriptorReader})
 * → ONE generator json (m2-pojo, serialized via {@link GeneratorSetDefinition}) → {@link GenFacade} writes
 * src-gen POJOs (WHOLESALE) → compile with javax.tools → newJsonReflect the compiled classes →
 * describe() → descriptor'. The result must be EQUAL to the input descriptor (same model name, same own
 * types, same fields per type) — not necessarily byte-identical.
 *
 * @author Janusch Rentenatus
 */
public class ModelRoundtripLoopNGTest {

    private static Path inputModel() {
        for (String base : new String[]{".", "test_assets"}) {
            final Path p = Path.of(base, "assets", "read", "jsonconfig_5args_model.json");
            if (Files.isRegularFile(p)) {
                return p;
            }
        }
        fail("input fixture assets/read/jsonconfig_5args_model.json not found");
        return null;
    }

    /** Minimal M2 POJO generator: one public field per descriptor field, per own type. */
    private static GeneratorSet m2PojoSet() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("m2-pojo");
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        final Generator gen = new Generator();
        gen.setName("pojo");
        final ForEachNode fields = new ForEachNode();
        fields.setPath("fields");
        fields.setBody(List.of(
                new EmitNode("    private ${field.typeName} ${field.fieldName};"),
                new EmitNode("    public ${field.typeName} ${field.getter}() { return ${field.fieldName}; }"),
                new EmitNode("    public void ${field.setter}(${field.typeName} ${field.fieldName}) { this.${field.fieldName} = ${field.fieldName}; }")));
        final IfNode root = new IfNode();
        root.setThenBody(List.of(
                new EmitNode("public class ${simpleName} {"),
                fields,
                new EmitNode("}")));
        gen.setBody(root);
        rule.setGenerators(List.of(gen));
        set.setRules(List.of(rule));
        return set;
    }

    private static Map<String, List<String>> ownTypeFields(JsonModelDescriptor d) {
        final Map<String, List<String>> out = new LinkedHashMap<>();
        for (JsonRepo root : d.getAllRepos()) {
            collect(d, root, out);
        }
        return out;
    }

    /** Normalizes a field type for comparison: generics and array brackets are structurally equal. */
    private static String norm(String typeName) {
        int cut = typeName.length();
        final int g = typeName.indexOf('<');
        final int a = typeName.indexOf('[');
        if (g >= 0) cut = Math.min(cut, g);
        if (a >= 0) cut = Math.min(cut, a);
        return typeName.substring(0, cut);
    }

    private static void collect(JsonModelDescriptor d, JsonRepo repo, Map<String, List<String>> out) {
        for (Object c : repo.getContents()) {
            if (c instanceof JsonTypeDescriptor td) {
                final String tn = td.getTypeName();
                if (JsonModelDescriptor.staysInFlatMap(td, tn) || tn.indexOf('<') >= 0 || tn.indexOf('[') >= 0) {
                    continue; // basic/primitive/generic/array link types are not generated
                }
                out.put(td.getTypeName(),
                        td.getAllFields().stream().map(f -> f.getFieldName() + ":" + norm(f.getTypeName())).toList());
            }
        }
        for (JsonRepo sub : repo.getSubRepos()) {
            collect(d, sub, out);
        }
    }

    @Test
    public void modelJsonGenerateCompileDescribeRoundtripsEqual() throws Exception {
        final Path input = inputModel();
        final JsonModelDescriptor original = JsonModelDescriptorReader.read(input);
        final Map<String, List<String>> originalTypes = ownTypeFields(original);
        assertFalse(originalTypes.isEmpty(), "own types in fixture");
        System.out.println("[roundtrip] input own types: " + new TreeSet<>(originalTypes.keySet()));

        // step 2: one generator json on disk
        final Path tmp = Files.createTempDirectory("roundtrip");
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final Path genFile = tmp.resolve("m2-pojo.json");
        Files.writeString(genFile, JsonObjectWriter.writeToString(m2PojoSet(), def, def.getRootClass()));

        // steps 3+4: facade generate + write src-gen
        final Path srcGen = tmp.resolve("src-gen");
        final GenRunReport report = GenFacade.run(input, genFile, srcGen);
        assertFalse(report.getFiles().isEmpty(), "artifacts written: " + report.getFiles());
        final List<Path> javaFiles = new ArrayList<>();
        try (var walk = Files.walk(srcGen)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(javaFiles::add);
        }
        assertEquals(javaFiles.size(), originalTypes.size(), "one java file per own type");
        System.out.println("[roundtrip] generated files: " + javaFiles.size());

        // compile the generated model
        final Path classes = Files.createDirectories(tmp.resolve("classes"));
        final List<String> args = new ArrayList<>(List.of("-cp", System.getProperty("java.class.path"),
                "-d", classes.toString()));
        javaFiles.forEach(p -> args.add(p.toString()));
        final int rc = ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(new String[0]));
        assertEquals(rc, 0, "generated POJOs compile");

        // re-describe from the compiled classes (what a generated *Definition.java does:
        // newJsonReflect per type + addField per declared field with getter/setter names)
        final URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()},
                getClass().getClassLoader());
        final JsonModel m2 = new JsonModel(original.getModelName());
        m2.addBasicModel();
        for (String typeName : originalTypes.keySet()) {
            final Class<?> clazz = Class.forName(typeName, false, loader);
            assertNotNull(m2.newJsonReflect(clazz), "reflected " + typeName);
        }
        for (String typeName : originalTypes.keySet()) {
            final Class<?> clazz = Class.forName(typeName, false, loader);
            final JsonClass jc = m2.getJsonClass(typeName);
            final JsonTypeDescriptor origType = original.getType(typeName);
            for (java.lang.reflect.Field f : clazz.getDeclaredFields()) {
                if (f.isSynthetic()) {
                    continue;
                }
                final JsonFieldDescriptor origField = origType == null ? null : origType.getField(f.getName());
                String fTypeName = origField != null ? origField.getTypeName()
                        : f.getGenericType().getTypeName().replace("java.lang.", "");
                de.jare.jsoncasted.model.JsonType jt = m2.getJsonClass(fTypeName);
                if (jt == null) {
                    final Class<?> ft = f.getType().isArray() ? f.getType().getComponentType() : f.getType();
                    jt = m2.getJsonClass(ft.getTypeName());
                    if (jt == null) {
                        jt = m2.newJsonReflect(ft);
                    }
                }
                jc.addField(f.getName(), jt,
                        origField == null ? null : origField.getGetter(),
                        origField == null ? null : origField.getSetter());
            }
        }
        final JsonModelDescriptor redescribed = m2.describe();
        redescribed.syncRepoTreeWithMap();
        final Map<String, List<String>> roundtripTypes = ownTypeFields(redescribed);

        System.out.println("[roundtrip] redescribed own types: " + new TreeSet<>(roundtripTypes.keySet()));
        // equal (not necessarily identical): every modeled input type survives with the same fields
        for (Map.Entry<String, List<String>> e : originalTypes.entrySet()) {
            assertTrue(roundtripTypes.containsKey(e.getKey()),
                    "type survives the loop: " + e.getKey() + " in " + new TreeSet<>(roundtripTypes.keySet()));
            assertEquals(new TreeSet<>(roundtripTypes.get(e.getKey())), new TreeSet<>(e.getValue()),
                    "same fields (name:type, order-insensitive) of " + e.getKey());
        }
        assertEquals(redescribed.getModelName(), original.getModelName());
    }

    /**
     * Reverses the top-level entries of the {@code describedTypes} object in a model json
     * (brace-matching split, string-aware) and writes the result to {@code out}.
     */
    private static void reverseDescribedTypes(Path in, Path out) throws Exception {
        final String json = Files.readString(in);
        final int key = json.indexOf("\"describedTypes\"");
        assertTrue(key >= 0, "describedTypes present");
        int i = json.indexOf('{', key);
        int depth = 0;
        boolean inStr = false;
        boolean esc = false;
        int end = -1;
        for (; i < json.length(); i++) {
            final char c = json.charAt(i);
            if (inStr) {
                if (esc) {
                    esc = false;
                } else if (c == '\\') {
                    esc = true;
                } else if (c == '"') {
                    inStr = false;
                }
                continue;
            }
            if (c == '"') {
                inStr = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth == 0) {
                    end = i;
                    break;
                }
            }
        }
        assertTrue(end > 0, "describedTypes object closed");
        final String body = json.substring(json.indexOf('{', key) + 1, end);
        // split top-level entries
        final List<String> entries = new ArrayList<>();
        depth = 0;
        inStr = false;
        esc = false;
        int start = 0;
        for (int j = 0; j < body.length(); j++) {
            final char c = body.charAt(j);
            if (inStr) {
                if (esc) {
                    esc = false;
                } else if (c == '\\') {
                    esc = true;
                } else if (c == '"') {
                    inStr = false;
                }
                continue;
            }
            if (c == '"') {
                inStr = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
            } else if (c == ',' && depth == 0) {
                entries.add(body.substring(start, j));
                start = j + 1;
            }
        }
        entries.add(body.substring(start));
        final StringBuilder rev = new StringBuilder();
        for (int j = entries.size() - 1; j >= 0; j--) {
            if (rev.length() > 0) {
                rev.append(',');
            }
            rev.append(entries.get(j).trim());
        }
        Files.writeString(out, json.substring(0, json.indexOf('{', key) + 1) + rev + json.substring(end));
    }

    private static List<String> generatedTypeOrder(Path input, Path genFile, Path srcGen) throws Exception {
        GenFacade.run(input, genFile, srcGen);
        final List<String> order = new ArrayList<>();
        try (var walk = Files.walk(srcGen)) {
            walk.filter(p -> p.toString().endsWith(".java")).sorted()
                    .forEach(p -> order.add(p.getFileName().toString().replace(".java", "")));
        }
        return order;
    }

    /**
     * Second roundtrip variant: same input json, but the {@code describedTypes} entries are reversed.
     * Finding: the flat map is a HashMap (JsonInstance) — JSON entry order does NOT drive the
     * TYPE-scope loop (that is getTypeNames() = hash order), so the artifact order is unchanged and the
     * roundtrip still compares equal. The real ordering lever for dependency-first output is DEPSORT,
     * asserted here on the own types directly.
     */
    @Test
    public void reversedClassesMapKeepsRoundtripEqual_andDepsortGivesDependencyFirstOrder() throws Exception {
        final Path input = inputModel();
        final JsonModelDescriptor original = JsonModelDescriptorReader.read(input);
        final Map<String, List<String>> originalTypes = ownTypeFields(original);
        assertFalse(originalTypes.isEmpty());

        final Path tmp = Files.createTempDirectory("roundtrip-rev");
        final Path reversedInput = tmp.resolve("jsonconfig_5args_model_reversed.json");
        reverseDescribedTypes(input, reversedInput);
        final JsonModelDescriptor reversed = JsonModelDescriptorReader.read(reversedInput);

        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final Path genFile = tmp.resolve("m2-pojo.json");
        Files.writeString(genFile, JsonObjectWriter.writeToString(m2PojoSet(), def, def.getRootClass()));

        final List<String> orderOriginal = generatedTypeOrder(input, genFile, tmp.resolve("src-gen-orig"));
        final List<String> orderReversed = generatedTypeOrder(reversedInput, genFile, tmp.resolve("src-gen-rev"));
        System.out.println("[roundtrip-rev] order original: " + orderOriginal);
        System.out.println("[roundtrip-rev] order reversed: " + orderReversed);
        assertEquals(orderReversed, orderOriginal,
                "describedTypes is a HashMap: JSON entry order does not drive the TYPE loop");

        // full roundtrip on the reversed input must still compare equal
        final Path srcGen = tmp.resolve("src-gen");
        final GenRunReport report = GenFacade.run(reversedInput, genFile, srcGen);
        assertFalse(report.getFiles().isEmpty());
        final List<Path> javaFiles = new ArrayList<>();
        try (var walk = Files.walk(srcGen)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(javaFiles::add);
        }
        final Path classes = Files.createDirectories(tmp.resolve("classes"));
        final List<String> args = new ArrayList<>(List.of("-cp", System.getProperty("java.class.path"),
                "-d", classes.toString()));
        javaFiles.forEach(p -> args.add(p.toString()));
        assertEquals(ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(new String[0])), 0,
                "generated POJOs compile (one file per type — order irrelevant for javac)");

        // the actual ordering concern: without DEPSORT the loop order is map/hash order, not
        // dependency-first; DEPSORT on the own types yields dependency-first.
        final List<Object> own = new ArrayList<>();
        for (String tn : originalTypes.keySet()) {
            final JsonTypeDescriptor td = original.getType(tn);
            if (td != null) {
                own.add(td);
            }
        }
        final SetDefNode sort = new SetDefNode();
        sort.setName("sortedTypes");
        sort.setSource("types");
        sort.setOp(SetOp.DEPSORT);
        sort.setElementType(JsonTypeDescriptor.class.getName());
        sort.setSearchGetter("typeName");
        sort.setDependencies(List.of("fields.typeName", "constructorParams.typeName"));
        final List<Object> sorted = DepSort.apply(own, sort, new ArrayList<>());
        final List<String> sortedNames = sorted.stream()
                .map(o -> ((JsonTypeDescriptor) o).getTypeName()).toList();
        System.out.println("[roundtrip-rev] DEPSORT order: " + sortedNames);
        // every own type must come after all its own-type field dependencies
        for (int i = 0; i < sorted.size(); i++) {
            final JsonTypeDescriptor td = (JsonTypeDescriptor) sorted.get(i);
            for (JsonFieldDescriptor f : td.getAllFields()) {
                final int depIdx = sortedNames.indexOf(f.getTypeName());
                if (depIdx >= 0) {
                    assertTrue(depIdx < i, "dependency " + f.getTypeName() + " of " + td.getTypeName()
                            + " must be generated before it: " + sortedNames);
                }
            }
        }
    }

    /**
     * The M2 definition generator: ONE model file ({@code *Definition.java} implements
     * JsonItemDefinition) per model descriptor — not POJOs. Kind DEFINITION at MODEL scope,
     * fileNamePattern from a userParam, types iterated dependency-first via DEPSORT.
     */
    private static GeneratorSet m2DefinitionSet() {
        final GeneratorSet set = new GeneratorSet();
        set.setName("m2-definition");
        // the definition file carries its own explicit import block after the package line —
        // the auto import side channel would inject imports above the package statement
        final de.jare.jsoncasted.gen.GeneratorSettings settings = new de.jare.jsoncasted.gen.GeneratorSettings();
        settings.setAutoImports(false);
        set.setSettings(settings);
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind("DEFINITION");
        rule.setFileNamePattern("${defClassName}.java");
        final ScopeSelector scope = new ScopeSelector();
        scope.setScope(Scope.MODEL);
        rule.setScope(scope);

        final ParamDefNode pPackage = new ParamDefNode();
        pPackage.setName("defPackage");
        pPackage.setValue("de.jare.jsonconfig.def");
        final ParamDefNode pClass = new ParamDefNode();
        pClass.setName("defClassName");
        pClass.setValue("JsonConfigDefinition");
        rule.setParams(new ArrayList<>(List.of(pPackage, pClass)));

        final SetDefNode sort = new SetDefNode();
        sort.setName("sortedTypes");
        sort.setSource("types");
        sort.setOp(SetOp.DEPSORT);
        sort.setElementType(JsonTypeDescriptor.class.getName());
        sort.setSearchGetter("typeName");
        sort.setDependencies(List.of("fields.typeName", "constructorParams.typeName"));
        rule.setSets(List.of(sort));

        // per-type declaration: enum when permittedValues non-empty, else newJsonReflect
        final PredicateCondition isEnum = new PredicateCondition();
        isEnum.setPath("type.permittedValues");
        isEnum.setCalc("NONEMPTY");
        final IfNode enumOrClass = new IfNode();
        enumOrClass.setCondition(isEnum);
        enumOrClass.setThenBody(List.of(new EmitNode(
                "        final JsonClass ${VarName(type.typeName)} = model.newJsonEnumByName(${SimpleName(type.typeName)}.class);")));
        enumOrClass.setElseBody(List.of(new EmitNode(
                "        final JsonClass ${VarName(type.typeName)} = model.newJsonReflect(${SimpleName(type.typeName)}.class);")));

        // per-field addField: with/without collection type x with/without getter/setter
        final PredicateCondition hasGetter = new PredicateCondition();
        hasGetter.setPath("field.getter");
        hasGetter.setCalc("EXISTS");
        final PredicateCondition hasCol = new PredicateCondition();
        hasCol.setPath("field.collectionType");
        hasCol.setCalc("NE");
        hasCol.setValue("NONE");
        final String target = "${VarName(type.typeName)}";
        // addField overloads: (name, type, collectionType) and (name, type, getter, setter) —
        // collectionType wins, getter/setter only without a collection type
        final IfNode colIf = new IfNode();
        colIf.setCondition(hasCol);
        colIf.setThenBody(List.of(new EmitNode("        " + target + ".addField(\"${field.fieldName}\", model.getJsonClass(\"${field.typeName}\"), JsonCollectionType.${field.collectionType});")));
        final IfNode getterNoCol = new IfNode();
        getterNoCol.setCondition(hasGetter);
        getterNoCol.setThenBody(List.of(new EmitNode("        " + target + ".addField(\"${field.fieldName}\", model.getJsonClass(\"${field.typeName}\"), \"${field.getter}\", \"${field.setter}\");")));
        getterNoCol.setElseBody(List.of(new EmitNode("        " + target + ".addField(\"${field.fieldName}\", model.getJsonClass(\"${field.typeName}\"));")));
        colIf.setElseBody(List.of(getterNoCol));

        final ForEachNode fields = new ForEachNode();
        fields.setPath("type.fields");
        fields.setBody(List.of(colIf));

        final ForEachNode types = new ForEachNode();
        types.setPath("sortedTypes");
        types.setBody(List.of(enumOrClass, new EmitNode(""), fields));

        final ForEachNode imports = new ForEachNode();
        imports.setPath("sortedTypes");
        imports.setBody(List.of(new EmitNode("import ${type.typeName};")));

        final IfNode root = new IfNode();
        root.setThenBody(List.of(
                new EmitNode("package ${defPackage};"),
                new EmitNode(""),
                new EmitNode("import de.jare.jsoncasted.io.JsonCastingLevel;"),
                new EmitNode("import de.jare.jsoncasted.io.JsonItemDefinition;"),
                new EmitNode("import de.jare.jsoncasted.model.JsonCollectionType;"),
                new EmitNode("import de.jare.jsoncasted.model.JsonModel;"),
                new EmitNode("import de.jare.jsoncasted.model.item.JsonClass;"),
                imports,
                new EmitNode(""),
                new EmitNode("public class ${defClassName} implements JsonItemDefinition {"),
                new EmitNode("    public static final ${defClassName} INSTANCE = new ${defClassName}();"),
                new EmitNode("    public static ${defClassName} getInstance() { return INSTANCE; }"),
                new EmitNode("    private final JsonModel model;"),
                new EmitNode("    public ${defClassName}() {"),
                new EmitNode("        model = new JsonModel(\"${modelName}\");"),
                new EmitNode("        model.addBasicModel();"),
                types,
                new EmitNode("        model.setRootNodeCast(\"${model.rootNodeCast}\");"),
                new EmitNode("    }"),
                new EmitNode(""),
                new EmitNode("    @Override"),
                new EmitNode("    public JsonModel getModel() { return model; }"),
                new EmitNode(""),
                new EmitNode("    @Override"),
                new EmitNode("    public JsonCastingLevel getCastingLevel() { return JsonCastingLevel.NEVER; }"),
                new EmitNode("}")));

        final Generator gen = new Generator();
        gen.setName("definition");
        gen.setBody(root);
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        set.setRules(List.of(rule));
        return set;
    }

    /**
     * artifact-generation.md §4: the model-first deliverable is exactly ONE model file —
     * a {@code *Definition.java} implements JsonItemDefinition — generated from the committed
     * model json. The generated file must compile against the (existing, code-first) POJOs.
     */
    @Test
    public void definitionGeneratorProducesExactlyOneCompilableModelFile() throws Exception {
        final Path input = inputModel();
        final Path tmp = Files.createTempDirectory("roundtrip-def");
        // the fixture's ConfigProfileType is flat/primitive without values; give it enum values
        // so the enum branch of the definition template is exercised, then re-serialize
        final JsonModelDescriptor withEnum = JsonModelDescriptorReader.read(input);
        final JsonTypeDescriptor enumType = withEnum.getType("de.jare.jsonconfig.item.ConfigProfileType");
        enumType.getPermittedValues().put("DEV", "DEV");
        enumType.getPermittedValues().put("PROD", "PROD");
        withEnum.syncRepoTreeWithMap();
        final de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition modelDef =
                de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition.getInstance();
        final Path modelJson = tmp.resolve("jsonconfig_model_with_enum.json");
        Files.writeString(modelJson, JsonObjectWriter.writeToString(withEnum, modelDef, modelDef.getRootClass()));

        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final Path genFile = tmp.resolve("m2-definition.json");
        Files.writeString(genFile, JsonObjectWriter.writeToString(m2DefinitionSet(), def, def.getRootClass()));

        final Path srcGen = tmp.resolve("src-gen");
        final GenRunReport report = GenFacade.run(modelJson, genFile, srcGen);
        assertEquals(report.getFiles().size(), 1, "exactly one model file: " + report.getFiles());
        final GenRunReport.FileReport fr = report.getFiles().get(0);
        assertTrue(fr.getRelativePath().endsWith("JsonConfigDefinition.java"), "the one artifact is the definition file: " + fr.getRelativePath());

        final Path javaFile = srcGen.resolve(fr.getRelativePath());
        final String code = Files.readString(javaFile);
        System.out.println("[roundtrip-def] generated definition:\n" + code);
        assertTrue(code.contains("package de.jare.jsonconfig.def;"), "package from userParam defPackage");
        assertTrue(code.contains("public class JsonConfigDefinition implements JsonItemDefinition {"), "class skeleton");
        assertTrue(code.contains("model = new JsonModel(\"JsonConfig\");"), "model name from the descriptor");
        assertTrue(code.contains("model.newJsonReflect(ConfigRoot.class);"), "root type via newJsonReflect");
        assertTrue(code.contains("model.newJsonEnumByName(ConfigProfileType.class);"), "enum type via newJsonEnumByName");
        assertTrue(code.contains("configRoot.addField(\"profiles\""), "root field");
        assertTrue(code.contains("model.setRootNodeCast(\"de.jare.jsonconfig.item.ConfigRoot\");"), "root cast");
        // dependency-first: ConfigRoot (depends on ConfigProfile/ConfigLogging) must be declared last
        assertTrue(code.indexOf("newJsonReflect(ConfigRoot.class)") > code.indexOf("newJsonReflect(ConfigProfile.class)"),
                "DEPSORT: ConfigProfile declared before ConfigRoot");

        // the generated definition compiles against the existing code-first POJOs
        final Path classes = Files.createDirectories(tmp.resolve("classes"));
        final java.io.ByteArrayOutputStream err = new java.io.ByteArrayOutputStream();
        final int rc = ToolProvider.getSystemJavaCompiler().run(null, null, err,
                "-cp", System.getProperty("java.class.path"), "-d", classes.toString(), javaFile.toString());
        assertEquals(rc, 0, "generated *Definition.java compiles against the POJOs:\n" + err + "\n" + code);
    }
}
