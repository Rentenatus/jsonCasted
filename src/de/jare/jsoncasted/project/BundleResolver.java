/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.project;

import java.io.File;
import java.util.Optional;

/**
 * The resolution interface a project hands to its bundles (concept CONCEPT_ProjectImports.md
 * section 3 - dependency inversion): the bundle depends on this interface only, never on the
 * project document in all its glory. The identity of a link is the bundle NAME; this resolver
 * turns the name into the physical bundle folder at runtime.
 *
 * @author Janusch Rentenatus
 */
public interface BundleResolver {

    /**
     * Resolves one import entry of a bundle descriptor through the binding resolution order
     * (PATH, PROJECT_LOCAL, ISOLATED-find, REPOSITORY, UNRESOLVED).
     *
     * @param entry the import entry, not null.
     * @return the resolution, never null; unresolved entries carry guidance in
     * {@link ResolvedBundle#problem()}.
     */
    ResolvedBundle resolve(BundleImport entry);

    /**
     * Project-local name search: the bundle folder of the wanted name in one of the project's
     * live partitions.
     *
     * @param name the bundle name (descriptor name), not null.
     * @return the live bundle folder, empty when no live partition carries the name.
     */
    Optional<File> findBundleByName(String name);
}
