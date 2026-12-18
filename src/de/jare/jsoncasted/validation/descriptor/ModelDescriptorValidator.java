/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor;

import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;

/**
 * Validator for a whole model descriptor (validation.md §4, Lane C) — mirrors
 * {@code de.jare.jsoncasted.validation.model.ModelValidator} for the file-based lane.
 *
 * @author Janusch Rentenatus
 */
@FunctionalInterface
public interface ModelDescriptorValidator {

    /**
     * Validates the given model descriptor.
     *
     * @param descriptor the descriptor to validate
     * @param context the validation context for reporting diagnostics
     */
    void validate(JsonModelDescriptor descriptor, DescriptorValidationContext context);
}
