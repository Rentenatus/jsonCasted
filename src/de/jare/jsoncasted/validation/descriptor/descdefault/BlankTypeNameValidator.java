/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationContext;
import de.jare.jsoncasted.validation.descriptor.TypeDescriptorValidator;

/**
 * Type-level rule: the type name must not be blank.
 *
 * @author Janusch Rentenatus
 */
public class BlankTypeNameValidator implements TypeDescriptorValidator {

    /** Diagnostic code for a blank type name. */
    public static final String CODE = "descriptor.type.name.blank";

    @Override
    public void validate(JsonTypeDescriptor type, DescriptorValidationContext context) {
        if (type.getTypeName() == null || type.getTypeName().isBlank()) {
            context.error(CODE, "typeName is blank", type);
        }
    }
}
