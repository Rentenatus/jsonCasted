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
}
