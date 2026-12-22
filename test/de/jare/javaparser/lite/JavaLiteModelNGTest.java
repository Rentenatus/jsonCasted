/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.validation.core.ValidationResult;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the code-first meta model of the Java Lite parse model (jc
 * docs/concepts/lite-parse-model.md §3): the definition validates cleanly and a lite compilation
 * unit survives a write→parse→build roundtrip through {@code javaparser_model.json} semantics.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteModelNGTest {

    private static LiteCompilationUnit sampleUnit() {
        final LiteCompilationUnit unit = new LiteCompilationUnit();
        unit.setPackageName("de.jare.demo");
        unit.setStartOffset(0);
        unit.setEndOffset(500);
        final ImportDecl imp = new ImportDecl();
        imp.setName("java.util.List");
        imp.setOffset(20);
        unit.setImports(List.of(imp));

        final TypeDecl type = new TypeDecl();
        type.setKind(TypeKind.CLASS);
        type.setName("Demo");
        type.setModifiers(List.of("public"));
        type.setAnnotations(List.of("@Deprecated"));
        type.setExtendsName("Base");
        type.setImplementsNames(List.of("Serializable"));
        type.setLeadingComments(List.of("// demo class"));
        type.setStartOffset(60);
        type.setBodyStart(100);
        type.setBodyEnd(490);

        final FieldDecl field = new FieldDecl();
        field.setModifiers(List.of("private", "static"));
        field.setType("int");
        field.setName("count");
        field.setInitializerRaw("42");
        type.setFields(List.of(field));

        final MethodDecl method = new MethodDecl();
        method.setModifiers(List.of("public"));
        method.setReturnType("int");
        method.setName("getCount");
        method.setBodyRaw("return count;");
        method.setSignatureStart(150);
        method.setBodyStart(200);
        method.setBodyEnd(230);
        final ParamDecl param = new ParamDecl();
        param.setType("String");
        param.setName("prefix");
        method.setParams(List.of(param));
        type.setMethods(List.of(method));

        type.setErrors(List.of(new ErrorNode(300, "unmatched brace", "{")));
        unit.setTypes(List.of(type));
        unit.setErrors(List.of(new ErrorNode(10, "stray token", "@")));
        return unit;
    }

    @Test
    public void definitionModelValidatesCleanly() {
        final LiteParseModelDefinition def = LiteParseModelDefinition.getInstance();
        final ValidationResult<?> result = def.validateDefinition();
        assertFalse(result.hasErrors(), "lite meta-model must have no validation errors: "
                + result.getDiagnostics());
    }

    @Test
    public void liteUnitSurvivesWriteReadRoundtrip() throws Exception {
        final LiteParseModelDefinition def = LiteParseModelDefinition.getInstance();
        final String json = JsonObjectWriter.writeToString(sampleUnit(), def, def.getRootClass());
        assertTrue(json.contains("\"_class\""), "class tags persisted: " + json);
        assertTrue(json.contains("\"kind\": \"class\""), "type kind persisted as literal: " + json);
        assertTrue(json.contains("\"bodyRaw\": \"return count;\""), "opaque body persisted");
        assertTrue(json.contains("\"rawText\": \"{\""), "error raw text persisted");
        assertTrue(json.contains("// demo class"), "leading comment persisted");

        final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(), def.getRootClass().getcName(),
                JsonDebugLevel.SIMPLE);
        final LiteCompilationUnit back = (LiteCompilationUnit) JsonBuilder.buildInstance(def.getModel(), false,
                res.getAnswer());

        assertEquals(back.getPackageName(), "de.jare.demo");
        assertEquals(back.getImports().get(0).getName(), "java.util.List");
        final TypeDecl t = back.getTypes().get(0);
        assertEquals(t.getKind(), TypeKind.CLASS);
        assertEquals(t.getName(), "Demo");
        assertEquals(t.getExtendsName(), "Base");
        assertEquals(t.getImplementsNames(), List.of("Serializable"));
        assertEquals(t.getLeadingComments(), List.of("// demo class"));
        assertEquals(t.getFields().get(0).getInitializerRaw(), "42");
        assertEquals(t.getMethods().get(0).getBodyRaw(), "return count;");
        assertEquals(t.getMethods().get(0).getParams().get(0).getName(), "prefix");
        assertEquals(t.getMethods().get(0).getBodyStart(), 200);
        assertEquals(t.getErrors().get(0).getMessage(), "unmatched brace");
        assertEquals(back.getErrors().get(0).getOffset(), 10);
    }
}
