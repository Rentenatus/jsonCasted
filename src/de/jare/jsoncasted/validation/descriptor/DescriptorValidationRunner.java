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
import de.jare.jsoncasted.validation.core.ValidationResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Runner of the descriptor validation lane (validation.md §4, Lane C): validates a
 * {@link JsonModelDescriptor} loaded from a {@code *_model.json} file with diagnostics instead
 * of exceptions. Mirrors {@code de.jare.jsoncasted.validation.model.ValidationRunner} — same
 * contributor wiring, different target object. The exception-based
 * {@link JsonModelDescriptor#validate()} stays as the hard gate for boot-critical invariants.
 *
 * <p>Usage:</p>
 * <pre>{@code
 * ValidationResult<DescriptorValidationDiagnostic> result =
 *         new DescriptorValidationRunner().addContributor(myContributor).validate(descriptor);
 * }</pre>
 *
 * @author Janusch Rentenatus
 */
public class DescriptorValidationRunner {

    private final List<DescriptorValidatorContributor> contributors = new ArrayList<>();

    public DescriptorValidationRunner() {
        contributors.add(new de.jare.jsoncasted.validation.descriptor.descdefault.CoreDescriptorValidatorContributor());
    }

    /**
     * Adds a validator contributor to this runner.
     *
     * @param contributor the contributor to add
     * @return this runner for method chaining
     */
    public DescriptorValidationRunner addContributor(DescriptorValidatorContributor contributor) {
        contributors.add(contributor);
        return this;
    }

    public List<DescriptorValidatorContributor> getContributors() {
        return Collections.unmodifiableList(contributors);
    }

    /**
     * Validates the given model descriptor: model validators on the descriptor itself, then type
     * validators on every described type and field validators on every field/constructor param,
     * then recurses into the repo descriptors.
     *
     * @param descriptor the descriptor to validate
     * @return the validation result containing all diagnostics
     */
    public ValidationResult<DescriptorValidationDiagnostic> validate(JsonModelDescriptor descriptor) {
        DescriptorValidatorRegistry registry = new DescriptorValidatorRegistry();
        for (DescriptorValidatorContributor contributor : contributors) {
            contributor.contribute(registry);
        }

        ValidationResult<DescriptorValidationDiagnostic> result = new ValidationResult<>();
        validate(descriptor, registry, result);
        return result;
    }

    private void validate(JsonModelDescriptor descriptor, DescriptorValidatorRegistry registry,
            ValidationResult<DescriptorValidationDiagnostic> result) {
        DescriptorValidationContext context = new DescriptorValidationContext(descriptor, result);

        for (ModelDescriptorValidator validator : registry.getModelValidators()) {
            validator.validate(descriptor, context);
        }

        // the flat map is complete in memory (normalizeRepoTree merges the repo tree into it)
        for (String typeName : descriptor.getTypeNames()) {
            final JsonTypeDescriptor type = descriptor.getType(typeName);
            if (type == null) {
                continue;
            }
            for (TypeDescriptorValidator validator : registry.getTypeValidators()) {
                validator.validate(type, context);
            }
            for (JsonFieldDescriptor field : type.getConstructorParams()) {
                runFieldValidators(field, registry, context);
            }
            for (JsonFieldDescriptor field : type.getFields()) {
                runFieldValidators(field, registry, context);
            }
        }

        // recurse into imported repo descriptors
        final Map<String, JsonModelDescriptor> repoDescriptors = descriptor.getRepoDescriptors();
        if (repoDescriptors != null) {
            for (JsonModelDescriptor sub : repoDescriptors.values()) {
                if (sub != null) {
                    validate(sub, registry, result);
                }
            }
        }
    }

    private void runFieldValidators(JsonFieldDescriptor field, DescriptorValidatorRegistry registry,
            DescriptorValidationContext context) {
        for (FieldDescriptorValidator validator : registry.getFieldValidators()) {
            validator.validate(field, context);
        }
    }
}
