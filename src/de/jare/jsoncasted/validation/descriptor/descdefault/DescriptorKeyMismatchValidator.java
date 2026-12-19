/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationContext;
import de.jare.jsoncasted.validation.descriptor.ModelDescriptorValidator;

/**
 * Model-level rule: every key of the flat describedTypes map must equal the typeName of its
 * descriptor, and no value may be null (both are hard errors in the exception-based validate()
 * today — here they are diagnostics).
 *
 * @author Janusch Rentenatus
 */
public class DescriptorKeyMismatchValidator implements ModelDescriptorValidator {

    /** Diagnostic code for a null descriptor value. */
    public static final String NULL_TYPE_CODE = "descriptor.type.null";
    /** Diagnostic code for a map key != typeName mismatch. */
    public static final String KEY_MISMATCH_CODE = "descriptor.key.mismatch";

    @Override
    public void validate(JsonModelDescriptor descriptor, DescriptorValidationContext context) {
        for (String key : descriptor.getTypeNames()) {
            final JsonTypeDescriptor type = descriptor.getType(key);
            if (type == null) {
                context.error(NULL_TYPE_CODE, "Descriptor type is null for key: " + key, descriptor);
            } else if (!key.equals(type.getTypeName())) {
                context.error(KEY_MISMATCH_CODE,
                        "Descriptor key mismatch: key=" + key + ", typeName=" + type.getTypeName(), type);
            }
        }
    }
}
