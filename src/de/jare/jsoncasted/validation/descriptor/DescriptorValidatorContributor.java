/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor;

/**
 * Contributes descriptor validators to the registry (validation.md §4, Lane C). Same pattern as
 * {@code de.jare.jsoncasted.validation.model.ValidatorContributor}, but for the file-based
 * {@code JsonModelDescriptor} lane. Domain contributors (e.g. Tarif/Produkt rules of a bundle)
 * plug in here via {@link DescriptorValidationRunner#addContributor}.
 *
 * @author Janusch Rentenatus
 */
public interface DescriptorValidatorContributor {

    /**
     * Contributes validators to the registry. Called by the runner to collect all validators.
     *
     * @param registry the registry to add validators to
     */
    default void contribute(DescriptorValidatorRegistry registry) {
        // Default implementation does nothing
    }
}
