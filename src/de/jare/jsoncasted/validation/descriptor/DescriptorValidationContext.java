/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor;

import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.validation.core.Severity;
import de.jare.jsoncasted.validation.core.ValidationResult;
import java.util.HashMap;
import java.util.Map;

/**
 * Validation context of the descriptor lane (Lane C) — holds the validated
 * {@link JsonModelDescriptor}, the result and an information map. Mirrors
 * {@code de.jare.jsoncasted.validation.model.ValidationContext}.
 *
 * @author Janusch Rentenatus
 */
public class DescriptorValidationContext {

    private final JsonModelDescriptor descriptor;
    private final ValidationResult<DescriptorValidationDiagnostic> result;
    private final Map<Object, Object> information;

    public DescriptorValidationContext(JsonModelDescriptor descriptor, ValidationResult<DescriptorValidationDiagnostic> result) {
        this.descriptor = descriptor;
        this.result = result;
        this.information = new HashMap<>();
    }

    /**
     * Returns the descriptor under validation.
     *
     * @return the model descriptor
     */
    public JsonModelDescriptor getDescriptor() {
        return descriptor;
    }

    /**
     * Returns the information map, a place to cache information.
     *
     * @return the information map
     */
    public Map<Object, Object> getInformation() {
        return information;
    }

    public void info(String code, String message, Object source) {
        result.add(new DescriptorValidationDiagnostic(Severity.INFO, code, message, source));
    }

    public void warning(String code, String message, Object source) {
        result.add(new DescriptorValidationDiagnostic(Severity.WARNING, code, message, source));
    }

    public void error(String code, String message, Object source) {
        result.add(new DescriptorValidationDiagnostic(Severity.ERROR, code, message, source));
    }
}
