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
 * Field-level rule: the field name must not be blank.
 *
 * @author Janusch Rentenatus
 */
public class BlankFieldNameValidator implements FieldDescriptorValidator {

    /** Diagnostic code for a blank field name. */
    public static final String CODE = "descriptor.field.name.blank";

    @Override
    public void validate(JsonFieldDescriptor field, DescriptorValidationContext context) {
        if (field.getFieldName() == null || field.getFieldName().isBlank()) {
            context.error(CODE, "fieldName is blank", field);
        }
    }
}
