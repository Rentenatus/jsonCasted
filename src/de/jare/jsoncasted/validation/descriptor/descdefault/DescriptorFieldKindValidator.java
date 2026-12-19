/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationContext;
import de.jare.jsoncasted.validation.descriptor.FieldDescriptorValidator;

/**
 * Field-level kind consistency rules on the descriptor lane (validation.md §5, Lane C) — the
 * file-based counterpart of the model-level FieldKindConsistencyValidator. {@code kind} is
 * persisted since the meta-model declares it; on legacy files without a kind entry it is null,
 * which is legal and means "constructor default" (INFO).
 *
 * @author Janusch Rentenatus
 */
public class DescriptorFieldKindValidator implements FieldDescriptorValidator {

    /** Diagnostic code for a null kind on a legacy descriptor (informational). */
    public static final String KIND_LEGACY_CODE = "descriptor.field.kind.legacy";
    /** Diagnostic code for DEFINITIONAL targeting primitive/box content. */
    public static final String DEFINITIONAL_PRIMITIVE_CODE = "descriptor.field.kind.definitional.primitive";
    /** Diagnostic code for REFERENCE targeting a primitive/box type. */
    public static final String REFERENCE_PRIMITIVE_CODE = "descriptor.field.kind.reference.primitive";
    /** Diagnostic code for ATTRIBUTE on a complex type. */
    public static final String ATTRIBUTE_COMPLEX_CODE = "descriptor.field.kind.attribute.complex";

    @Override
    public void validate(JsonFieldDescriptor field, DescriptorValidationContext context) {
        final var kind = field.getKind();
        if (kind == null) {
            context.info(KIND_LEGACY_CODE,
                    "kind not persisted (legacy file), constructor default applies: " + field.getFieldName(), field);
            return;
        }
        final String typeName = field.getTypeName();
        final JsonTypeDescriptor described = typeName == null ? null : context.getDescriptor().getType(typeName);
        final boolean simple = DescriptorSupport.isSimpleType(typeName, described);
        switch (kind) {
            case DEFINITIONAL -> {
                if (simple) {
                    context.error(DEFINITIONAL_PRIMITIVE_CODE,
                            "DEFINITIONAL field must target non-primitive content: " + field.getFieldName(), field);
                }
            }
            case REFERENCE -> {
                if (simple) {
                    context.error(REFERENCE_PRIMITIVE_CODE,
                            "REFERENCE field must not target a primitive/box type: " + field.getFieldName(), field);
                }
            }
            case ATTRIBUTE -> {
                if (typeName != null && !typeName.isBlank() && !simple) {
                    context.warning(ATTRIBUTE_COMPLEX_CODE,
                            "ATTRIBUTE field on a complex type, expected CONTAINMENT/REFERENCE: " + field.getFieldName(), field);
                }
            }
            default -> {
                // CONTAINMENT: no further kind/type rule
            }
        }
    }
}
