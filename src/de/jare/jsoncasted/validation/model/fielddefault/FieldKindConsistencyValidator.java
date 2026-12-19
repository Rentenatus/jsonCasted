/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.model.fielddefault;

import de.jare.jsoncasted.model.FieldKind;
import de.jare.jsoncasted.model.JsonType;
import de.jare.jsoncasted.model.item.JsonField;
import de.jare.jsoncasted.model.item.JsonMap;
import de.jare.jsoncasted.validation.model.FieldValidator;
import de.jare.jsoncasted.validation.model.ValidationContext;

/**
 * Consistency rules between a field's {@link FieldKind} and its declared type
 * (validation.md §5, Lane A — the POJO model level).
 *
 * <ul>
 *   <li>kind == null → ERROR (a JsonField always gets a constructor default; null means it was broken)</li>
 *   <li>DEFINITIONAL only with a non-primitive, non-box target/element type
 *       (a single object field may be definitional, e.g. the meta-model's mappingAllFields note)</li>
 *   <li>REFERENCE not on a primitive/box target type</li>
 *   <li>ATTRIBUTE not on a complex (non-primitive, non-box) type → WARNING</li>
 * </ul>
 *
 * @author Janusch Rentenatus
 */
public class FieldKindConsistencyValidator implements FieldValidator {

    /** Diagnostic code for a missing field kind. */
    public static final String KIND_MISSING_CODE = "field.kind.missing";
    /** Diagnostic code for DEFINITIONAL with a primitive/box target or element type. */
    public static final String DEFINITIONAL_PRIMITIVE_CODE = "field.kind.definitional.primitive";
    /** Diagnostic code for REFERENCE on a primitive/box target type. */
    public static final String REFERENCE_PRIMITIVE_CODE = "field.kind.reference.primitive";
    /** Diagnostic code for ATTRIBUTE on a complex type. */
    public static final String ATTRIBUTE_COMPLEX_CODE = "field.kind.attribute.complex";

    @Override
    public void validate(JsonField field, ValidationContext context) {
        final FieldKind kind = field.getKind();
        if (kind == null) {
            context.error(KIND_MISSING_CODE, "Field kind is null: " + field.getfName(), field);
            return;
        }
        final JsonType jType = field.getjType();
        switch (kind) {
            case DEFINITIONAL -> validateDefinitional(field, jType, context);
            case REFERENCE -> {
                if (jType == null || jType.isBoxOrPrimitive()) {
                    context.error(REFERENCE_PRIMITIVE_CODE,
                            "REFERENCE field must not target a primitive/box type: " + field.getfName(), field);
                }
            }
            case ATTRIBUTE -> {
                if (jType != null && !jType.isBoxOrPrimitive()) {
                    context.warning(ATTRIBUTE_COMPLEX_CODE,
                            "ATTRIBUTE field on a complex type, expected CONTAINMENT/REFERENCE: " + field.getfName(), field);
                }
            }
            default -> {
                // CONTAINMENT: no further kind/type rule
            }
        }
    }

    private void validateDefinitional(JsonField field, JsonType jType, ValidationContext context) {
        if (jType == null) {
            return; // missing type is reported by FieldTypeMissingValidator
        }
        // target/element type: the item class of a map, the item type itself for list/array
        // and single object fields (a single object field may be definitional, e.g. a note)
        final JsonType elementType = jType instanceof JsonMap jMap ? jMap.getItemClass() : jType;
        if (elementType == null || elementType.isBoxOrPrimitive()) {
            context.error(DEFINITIONAL_PRIMITIVE_CODE,
                    "DEFINITIONAL field must target non-primitive content: " + field.getfName(), field);
        }
    }
}
