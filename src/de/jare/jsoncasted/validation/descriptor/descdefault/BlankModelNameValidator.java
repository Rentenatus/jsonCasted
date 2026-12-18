/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationContext;
import de.jare.jsoncasted.validation.descriptor.ModelDescriptorValidator;

/**
 * Model-level rule: the model name must not be blank.
 *
 * @author Janusch Rentenatus
 */
public class BlankModelNameValidator implements ModelDescriptorValidator {

    /** Diagnostic code for a blank model name. */
    public static final String CODE = "descriptor.model.name.blank";

    @Override
    public void validate(JsonModelDescriptor descriptor, DescriptorValidationContext context) {
        if (descriptor.getModelName() == null || descriptor.getModelName().isBlank()) {
            context.error(CODE, "modelName is blank", descriptor);
        }
    }
}
