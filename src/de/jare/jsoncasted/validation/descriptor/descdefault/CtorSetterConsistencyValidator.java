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
 * Field-level rule: constructor params must not declare a setter; a plain field with a getter
 * must also declare a setter. These are hard errors in the exception-based
 * {@code JsonFieldDescriptor.validate()} today — here they are diagnostics.
 *
 * @author Janusch Rentenatus
 */
public class CtorSetterConsistencyValidator implements FieldDescriptorValidator {

    /** Diagnostic code for a constructor param declaring a setter. */
    public static final String CTOR_WITH_SETTER_CODE = "descriptor.field.ctor.with.setter";
    /** Diagnostic code for a getter without a setter on a non-constructor field. */
    public static final String GETTER_WITHOUT_SETTER_CODE = "descriptor.field.getter.without.setter";

    @Override
    public void validate(JsonFieldDescriptor field, DescriptorValidationContext context) {
        if (field.isConstructorParam() && field.getSetter() != null) {
            context.error(CTOR_WITH_SETTER_CODE,
                    "Constructor param must not have a setter: " + field.getFieldName(), field);
        }
        if (!field.isConstructorParam() && field.getGetter() != null && field.getSetter() == null) {
            context.error(GETTER_WITHOUT_SETTER_CODE,
                    "Field with getter must also declare a setter: " + field.getFieldName(), field);
        }
    }
}
