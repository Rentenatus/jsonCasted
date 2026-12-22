/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor;

import de.jare.impltest.lib.SharedBox;
import de.jare.impltest.lib.SharedNode;
import de.jare.jsoncasted.model.FieldKind;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.validation.core.ValidationResult;
import de.jare.jsoncasted.validation.descriptor.descdefault.BlankModelNameValidator;
import de.jare.jsoncasted.validation.descriptor.descdefault.CtorSetterConsistencyValidator;
import de.jare.jsoncasted.validation.descriptor.descdefault.DescriptorFieldKindValidator;
import de.jare.jsoncasted.validation.descriptor.descdefault.DescriptorKeyMismatchValidator;
import de.jare.jsoncasted.validation.descriptor.descdefault.RepoTreeConsistencyValidator;
import de.jare.jsoncasted.validation.descriptor.descdefault.UnregisteredFieldTypeValidator;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the descriptor validation lane (validation.md §4, Lane C): a described model passes
 * cleanly, every core rule fires on a deliberately broken descriptor, a legacy descriptor without
 * persisted kind yields INFO not ERROR, and custom contributors plug in via addContributor.
 *
 * @author Janusch Rentenatus
 */
public class DescriptorValidationNGTest {

    private static JsonModelDescriptor describedModel() {
        final JsonModel m = new JsonModel("descValid");
        m.addBasicModel();
        final var node = m.newJsonReflect(SharedNode.class);
        node.addField("text", m.getJsonClass("String"));
        final var box = m.newJsonReflect(SharedBox.class);
        box.addField("inner", node);
        return m.describe();
    }

    private static List<DescriptorValidationDiagnostic> run(JsonModelDescriptor d) {
        final ValidationResult<DescriptorValidationDiagnostic> result = new DescriptorValidationRunner().validate(d);
        return result.getDiagnostics();
    }

    private static boolean hasCode(List<DescriptorValidationDiagnostic> found, String code) {
        return found.stream().anyMatch(d -> code.equals(d.getCode()));
    }

    private static JsonFieldDescriptor firstField(JsonModelDescriptor d, String typeName) {
        final JsonTypeDescriptor t = d.getType(typeName);
        return t.getFields().get(0);
    }

    private static void addField(JsonTypeDescriptor t, JsonFieldDescriptor f) {
        final List<JsonFieldDescriptor> copy = new java.util.ArrayList<>(t.getFields());
        copy.add(f);
        t.setFields(copy);
    }

    private static void addCtorParam(JsonTypeDescriptor t, JsonFieldDescriptor f) {
        final List<JsonFieldDescriptor> copy = new java.util.ArrayList<>(t.getConstructorParams());
        copy.add(f);
        t.setConstructorParams(copy);
    }

    @Test
    public void describedModelHasNoErrors() {
        final List<DescriptorValidationDiagnostic> found = run(describedModel());
        assertFalse(found.stream().anyMatch(d -> d.getSeverity() == de.jare.jsoncasted.validation.core.Severity.ERROR),
                "described model must have no errors: " + found);
    }

    @Test
    public void blankModelNameIsError() {
        final JsonModelDescriptor d = new JsonModelDescriptor("  ");
        assertTrue(hasCode(run(d), BlankModelNameValidator.CODE), "blank modelName must be an error");
    }

    @Test
    public void keyMismatchIsError() {
        final JsonModelDescriptor d = describedModel();
        final JsonTypeDescriptor box = d.getType(SharedBox.class.getTypeName());
        d.getDescribedTypes().put("wrong.key", box);
        assertTrue(hasCode(run(d), DescriptorKeyMismatchValidator.KEY_MISMATCH_CODE), "wrong map key must be an error");
    }

    @Test
    public void definitionalOnPrimitiveIsError() {
        final JsonModelDescriptor d = describedModel();
        final JsonFieldDescriptor f = firstField(d, SharedBox.class.getTypeName());
        f.setKind(FieldKind.DEFINITIONAL); // field targets a complex type here; force primitive target instead
        final JsonFieldDescriptor prim = new JsonFieldDescriptor("prim", "String", JsonCollectionType.NONE, true, false, "getPrim", "setPrim");
        prim.setKind(FieldKind.DEFINITIONAL);
        addField(d.getType(SharedBox.class.getTypeName()), prim);
        assertTrue(hasCode(run(d), DescriptorFieldKindValidator.DEFINITIONAL_PRIMITIVE_CODE),
                "DEFINITIONAL on a primitive target must be an error");
    }

    @Test
    public void referenceOnPrimitiveIsError() {
        final JsonModelDescriptor d = describedModel();
        final JsonFieldDescriptor prim = new JsonFieldDescriptor("primRef", "int", JsonCollectionType.NONE, true, false, "getPrimRef", "setPrimRef");
        prim.setKind(FieldKind.REFERENCE);
        addField(d.getType(SharedBox.class.getTypeName()), prim);
        assertTrue(hasCode(run(d), DescriptorFieldKindValidator.REFERENCE_PRIMITIVE_CODE),
                "REFERENCE on a primitive target must be an error");
    }

    @Test
    public void attributeOnComplexIsWarning() {
        final JsonModelDescriptor d = describedModel();
        final JsonFieldDescriptor attr = new JsonFieldDescriptor("complexAttr", SharedNode.class.getTypeName(),
                JsonCollectionType.NONE, true, false, "getComplexAttr", "setComplexAttr");
        attr.setKind(FieldKind.ATTRIBUTE);
        addField(d.getType(SharedBox.class.getTypeName()), attr);
        final List<DescriptorValidationDiagnostic> found = run(d);
        assertTrue(hasCode(found, DescriptorFieldKindValidator.ATTRIBUTE_COMPLEX_CODE),
                "ATTRIBUTE on a complex type must be a warning");
    }

    @Test
    public void legacyNullKindIsInfoNotError() {
        final JsonModelDescriptor d = describedModel();
        for (String name : d.getTypeNames()) {
            final JsonTypeDescriptor t = d.getType(name);
            for (JsonFieldDescriptor f : t.getFields()) {
                f.setKind(null);
            }
            for (JsonFieldDescriptor f : t.getConstructorParams()) {
                f.setKind(null);
            }
        }
        final List<DescriptorValidationDiagnostic> found = run(d);
        assertTrue(hasCode(found, DescriptorFieldKindValidator.KIND_LEGACY_CODE), "null kind must produce INFO");
        assertFalse(found.stream().anyMatch(x -> x.getSeverity() == de.jare.jsoncasted.validation.core.Severity.ERROR
                && x.getCode() != null && x.getCode().startsWith("descriptor.field.kind.")),
                "null kind must not produce kind ERRORs: " + found);
    }

    @Test
    public void ctorParamWithSetterIsError() {
        final JsonModelDescriptor d = describedModel();
        final JsonFieldDescriptor ctor = new JsonFieldDescriptor("ctorParam", "String", JsonCollectionType.NONE, true, true, null, "setCtorParam");
        addCtorParam(d.getType(SharedBox.class.getTypeName()), ctor);
        assertTrue(hasCode(run(d), CtorSetterConsistencyValidator.CTOR_WITH_SETTER_CODE),
                "ctor param with setter must be an error");
    }

    @Test
    public void unregisteredFieldTypeIsWarning() {
        final JsonModelDescriptor d = describedModel();
        final JsonFieldDescriptor ghost = new JsonFieldDescriptor("ghost", "no.such.Type", JsonCollectionType.NONE, true, false, "getGhost", "setGhost");
        addField(d.getType(SharedBox.class.getTypeName()), ghost);
        assertTrue(hasCode(run(d), UnregisteredFieldTypeValidator.CODE), "unknown field type must be a warning");
    }

    @Test
    public void foreignLeafInRepoTreeIsError() {
        final JsonModelDescriptor d = describedModel();
        d.getClassesRepo().getContents().add(d.getType("String")); // basic type must never be a tree leaf
        assertTrue(hasCode(run(d), RepoTreeConsistencyValidator.TREE_FOREIGN_LEAF_CODE),
                "basic type as tree leaf must be an error");
    }

    @Test
    public void customContributorPlugsIn() {
        final JsonModelDescriptor d = describedModel();
        final DescriptorValidationRunner runner = new DescriptorValidationRunner()
                .addContributor(new DescriptorValidatorContributor() {
                    @Override
                    public void contribute(DescriptorValidatorRegistry registry) {
                        registry.addModelValidator((descriptor, context) ->
                                context.error("domain.test.rule", "custom domain rule fired", descriptor));
                    }
                });
        final ValidationResult<DescriptorValidationDiagnostic> result = runner.validate(d);
        assertTrue(result.getDiagnostics().stream().anyMatch(x -> "domain.test.rule".equals(x.getCode())),
                "custom contributor must be executed");
    }
}
