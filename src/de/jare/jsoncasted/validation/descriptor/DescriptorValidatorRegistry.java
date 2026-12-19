/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Registry of descriptor validators (Lane C) — mirrors
 * {@code de.jare.jsoncasted.validation.model.ValidatorRegistry}.
 *
 * @author Janusch Rentenatus
 */
public class DescriptorValidatorRegistry {

    private final List<ModelDescriptorValidator> modelValidators = new ArrayList<>();
    private final List<TypeDescriptorValidator> typeValidators = new ArrayList<>();
    private final List<FieldDescriptorValidator> fieldValidators = new ArrayList<>();

    public DescriptorValidatorRegistry addModelValidator(ModelDescriptorValidator validator) {
        modelValidators.add(validator);
        return this;
    }

    public DescriptorValidatorRegistry addTypeValidator(TypeDescriptorValidator validator) {
        typeValidators.add(validator);
        return this;
    }

    public DescriptorValidatorRegistry addFieldValidator(FieldDescriptorValidator validator) {
        fieldValidators.add(validator);
        return this;
    }

    public List<ModelDescriptorValidator> getModelValidators() {
        return Collections.unmodifiableList(modelValidators);
    }

    public List<TypeDescriptorValidator> getTypeValidators() {
        return Collections.unmodifiableList(typeValidators);
    }

    public List<FieldDescriptorValidator> getFieldValidators() {
        return Collections.unmodifiableList(fieldValidators);
    }

    public int getTotalValidatorCount() {
        return modelValidators.size() + typeValidators.size() + fieldValidators.size();
    }

    public void clear() {
        modelValidators.clear();
        typeValidators.clear();
        fieldValidators.clear();
    }
}
