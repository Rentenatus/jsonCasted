/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.validation.descriptor.DescriptorValidatorContributor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidatorRegistry;

/**
 * Core contributor of the descriptor validation lane (validation.md §4, Lane C): registers the
 * structural core rules — blank names, key/typeName consistency, ctor/setter consistency,
 * unregistered field types, field kind consistency and repo tree consistency. Registered by
 * default in {@code DescriptorValidationRunner}.
 *
 * @author Janusch Rentenatus
 */
public class CoreDescriptorValidatorContributor implements DescriptorValidatorContributor {

    @Override
    public void contribute(DescriptorValidatorRegistry registry) {
        // model level
        registry.addModelValidator(new BlankModelNameValidator());
        registry.addModelValidator(new DescriptorKeyMismatchValidator());
        registry.addModelValidator(new RepoTreeConsistencyValidator());
        registry.addModelValidator(new GeneratorLevelRulesValidator());

        // type level
        registry.addTypeValidator(new BlankTypeNameValidator());

        // field level
        registry.addFieldValidator(new BlankFieldNameValidator());
        registry.addFieldValidator(new UnregisteredFieldTypeValidator());
        registry.addFieldValidator(new DescriptorFieldKindValidator());
        registry.addFieldValidator(new CtorSetterConsistencyValidator());
    }
}
