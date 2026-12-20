/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.model.JsonRepo;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationContext;
import de.jare.jsoncasted.validation.descriptor.ModelDescriptorValidator;
import java.util.List;

/**
 * Model-level rule of the package tree (package-tree.md, variant C4): the persisted
 * {@code rootRepo} tree hosts only OWN modeled types; basic/primitive, the root Object and
 * EXTERNAL/DEEP_EXTERNAL clones stay in the flat describedTypes map. A missing tree means a
 * legacy file — legal, reported as INFO (normalizeRepoTree builds it in-memory on load).
 *
 * @author Janusch Rentenatus
 */
public class RepoTreeConsistencyValidator implements ModelDescriptorValidator {

    /** Diagnostic code for a missing repo tree (legacy file). */
    public static final String TREE_MISSING_CODE = "descriptor.repo.tree.missing";
    /** Diagnostic code for a non-own or non-modeled type found inside the tree. */
    public static final String TREE_FOREIGN_LEAF_CODE = "descriptor.repo.tree.foreign.leaf";
    /** Diagnostic code for a tree leaf that is not present in the flat map. */
    public static final String TREE_UNKNOWN_LEAF_CODE = "descriptor.repo.tree.unknown.leaf";

    @Override
    public void validate(JsonModelDescriptor descriptor, DescriptorValidationContext context) {
        // C5 (package-tree.md §3.6): the persisted shape is the four level repos; a legacy
        // single rootRepo is valid input and migrated on load (migrateLegacyRootRepo)
        final List<JsonRepo> roots = descriptor.getAllRepos();
        if (roots.isEmpty()) {
            context.info(TREE_MISSING_CODE,
                    "no repo trees (legacy flat file) - normalizeRepoTree builds them on load", descriptor);
            return;
        }
        for (JsonRepo root : roots) {
            checkRepo(root, descriptor, context);
        }
    }

    private void checkRepo(JsonRepo repo, JsonModelDescriptor descriptor, DescriptorValidationContext context) {
        if (repo.getContents() != null) {
            for (Object content : repo.getContents()) {
                if (content instanceof JsonTypeDescriptor leaf) {
                    final String name = leaf.getTypeName();
                    // C5: own enums are primitive-flagged (nodeType STRING) but belong into
                    // enumsRepo — only basic/external truly-primitive leaves are foreign here
                    if (JsonModelDescriptor.staysInFlatMap(leaf, name)
                            || DescriptorSupport.BASIC_NAMES.contains(name)) {
                        context.error(TREE_FOREIGN_LEAF_CODE,
                                "basic/primitive/external type must not be a repo tree leaf: " + name, leaf);
                    }
                    if (descriptor.getType(name) == null) {
                        context.error(TREE_UNKNOWN_LEAF_CODE,
                                "repo tree leaf is not in the flat describedTypes map: " + name, leaf);
                    }
                }
            }
        }
        if (repo.getSubRepos() != null) {
            for (JsonRepo sub : repo.getSubRepos()) {
                checkRepo(sub, descriptor, context);
            }
        }
    }
}
