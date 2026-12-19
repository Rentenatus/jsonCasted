/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor;

import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.validation.core.Diagnostic;
import de.jare.jsoncasted.validation.core.Severity;

/**
 * Diagnostic of the descriptor validation lane (validation.md §4, Lane C). Source is one of
 * {@link JsonModelDescriptor}, {@link JsonTypeDescriptor}, {@link JsonFieldDescriptor}.
 *
 * @author Janusch Rentenatus
 */
public class DescriptorValidationDiagnostic implements Diagnostic {

    private final Severity severity;
    private final String code;
    private final String message;
    private final Object source;

    public DescriptorValidationDiagnostic(Severity severity, String code, String message, Object source) {
        this.severity = severity;
        this.code = code;
        this.message = message;
        this.source = source;
    }

    @Override
    public Severity getSeverity() {
        return severity;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

    /**
     * Returns the source object that caused this diagnostic.
     *
     * @return the source object
     */
    public Object getSource() {
        return source;
    }

    @Override
    public String prettyLine() {
        return "[" + severity + "] " + code + ": " + message + " (source: " + describeSource(source) + ")";
    }

    private static String describeSource(Object source) {
        if (source instanceof JsonModelDescriptor d) {
            return "model '" + d.getModelName() + "'";
        }
        if (source instanceof JsonTypeDescriptor t) {
            return "type '" + t.getTypeName() + "'";
        }
        if (source instanceof JsonFieldDescriptor f) {
            return "field '" + f.getFieldName() + "'";
        }
        return source == null ? "?" : source.toString();
    }

    @Override
    public String toString() {
        return prettyLine();
    }
}
