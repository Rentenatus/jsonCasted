/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.model;

import de.jare.impltest.lib.SharedBox;
import de.jare.impltest.lib.SharedNode;
import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.model.FieldKind;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.item.JsonField;
import de.jare.jsoncasted.model.item.JsonMap;
import de.jare.jsoncasted.validation.core.ValidationResult;
import de.jare.jsoncasted.validation.model.fielddefault.FieldKindConsistencyValidator;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the field-kind consistency rules (validation.md §5, Lane A — POJO model validation):
 * DEFINITIONAL only on map/list of non-primitive elements, REFERENCE not on primitive/box types,
 * ATTRIBUTE not on complex types, kind never null.
 *
 * @author Janusch Rentenatus
 */
public class FieldKindValidatorNGTest {

    private static List<ValidationDiagnostic> kindDiagnostics(JsonModel model) {
        final ValidationResult<ValidationDiagnostic> result = new ValidationRunner().validate(model);
        return result.getDiagnostics().stream()
                .filter(d -> d.getCode() != null && d.getCode().startsWith("field.kind."))
                .toList();
    }

    private static void assertHasCode(List<ValidationDiagnostic> found, String code, String fieldName) {
        for (ValidationDiagnostic d : found) {
            if (code.equals(d.getCode())) {
                if (fieldName == null) {
                    return;
                }
                if (d.getSource() instanceof JsonField field && fieldName.equals(field.getfName())) {
                    return;
                }
            }
        }
        fail("expected diagnostic " + code + " on field " + fieldName + " but got " + found);
    }

    private static JsonModel validModel() {
        final JsonModel m = new JsonModel("kindValid");
        m.addBasicModel();
        final JsonClass node = m.newJsonReflect(SharedNode.class);
        node.addField("text", m.getJsonClass("String"));
        final JsonClass box = m.newJsonReflect(SharedBox.class);
        box.addField("name", m.getJsonClass("String")); // ATTRIBUTE
        box.addField("inner", node); // CONTAINMENT
        box.addField("ref", node).makeAsReference(); // REFERENCE to a class type
        final JsonMap registry = m.newRawJsonMapIndividually((new JsonInstance<SharedNode>()).getClass(), (String) null, node);
        box.addField("registry", registry).makeAsDefinitional(); // DEFINITIONAL map of complex values
        return m;
    }

    @Test
    public void validKindDeclarationsProduceNoKindDiagnostics() {
        assertTrue(kindDiagnostics(validModel()).isEmpty(),
                "valid model must have no field.kind.* diagnostics: " + kindDiagnostics(validModel()));
    }

    @Test
    public void definitionalOnPlainObjectFieldIsAllowed() {
        // a single object field may be definitional (meta-model precedent: mappingAllFields note)
        final JsonModel m = validModel();
        final JsonClass box = m.getJsonClass(SharedBox.class.getTypeName());
        box.addField("plainObj", m.getJsonClass(SharedNode.class.getTypeName())).makeAsDefinitional();
        assertTrue(kindDiagnostics(m).isEmpty(), "plain definitional object field must be accepted");
    }

    @Test
    public void definitionalOnPrimitiveMapIsError() {
        final JsonModel m = validModel();
        final JsonClass box = m.getJsonClass(SharedBox.class.getTypeName());
        final JsonMap stringMap = m.newRawJsonMapIndividually((new JsonInstance<String>()).getClass(), (String) null, m.getJsonClass("String"));
        box.addField("stringMap", stringMap).makeAsDefinitional();
        final List<ValidationDiagnostic> found = kindDiagnostics(m);
        assertHasCode(found, FieldKindConsistencyValidator.DEFINITIONAL_PRIMITIVE_CODE, "stringMap");
    }

    @Test
    public void definitionalOnPrimitiveListIsError() {
        final JsonModel m = validModel();
        final JsonClass box = m.getJsonClass(SharedBox.class.getTypeName());
        box.addField("stringList", m.getJsonClass("String"), JsonCollectionType.LIST).makeAsDefinitional();
        final List<ValidationDiagnostic> found = kindDiagnostics(m);
        assertHasCode(found, FieldKindConsistencyValidator.DEFINITIONAL_PRIMITIVE_CODE, "stringList");
    }

    @Test
    public void referenceOnPrimitiveIsError() {
        final JsonModel m = validModel();
        final JsonClass box = m.getJsonClass(SharedBox.class.getTypeName());
        box.addField("stringRef", m.getJsonClass("String")).makeAsReference();
        final List<ValidationDiagnostic> found = kindDiagnostics(m);
        assertHasCode(found, FieldKindConsistencyValidator.REFERENCE_PRIMITIVE_CODE, "stringRef");
    }

    @Test
    public void attributeOnComplexTypeIsWarning() {
        final JsonModel m = validModel();
        final JsonClass box = m.getJsonClass(SharedBox.class.getTypeName());
        box.addField("complexAttr", m.getJsonClass(SharedNode.class.getTypeName())).setKind(FieldKind.ATTRIBUTE);
        final List<ValidationDiagnostic> found = kindDiagnostics(m);
        assertHasCode(found, FieldKindConsistencyValidator.ATTRIBUTE_COMPLEX_CODE, "complexAttr");
    }

    @Test
    public void nullKindIsError() {
        final JsonModel m = validModel();
        final JsonClass box = m.getJsonClass(SharedBox.class.getTypeName());
        final JsonField f = box.addField("broken", m.getJsonClass("String"));
        f.setKind(null);
        final List<ValidationDiagnostic> found = kindDiagnostics(m);
        assertHasCode(found, FieldKindConsistencyValidator.KIND_MISSING_CODE, "broken");
    }
}
