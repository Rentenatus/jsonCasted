/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationContext;
import de.jare.jsoncasted.validation.descriptor.FieldDescriptorValidator;

/**
 * Field-level rule: a declared typeName should resolve to a described type (basic names and the
 * root Object are always fine) — otherwise WARNING, mirroring the model-level
 * UnregisteredReferenceTypeValidator.
 *
 * @author Janusch Rentenatus
 */
public class UnregisteredFieldTypeValidator implements FieldDescriptorValidator {

    /** Diagnostic code for an unresolvable field type name. */
    public static final String CODE = "descriptor.field.type.unregistered";

    @Override
    public void validate(JsonFieldDescriptor field, DescriptorValidationContext context) {
        final String typeName = field.getTypeName();
        if (typeName == null || typeName.isBlank() || DescriptorSupport.BASIC_NAMES.contains(typeName)) {
            return;
        }
        if (context.getDescriptor().getType(typeName) == null) {
            context.warning(CODE, "Field type not described in this model: " + typeName
                    + " (field " + field.getFieldName() + ")", field);
        }
    }
}
