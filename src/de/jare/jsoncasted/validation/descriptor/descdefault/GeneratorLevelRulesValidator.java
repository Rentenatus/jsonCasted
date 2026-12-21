/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.gen.engine.GeneratorEngine;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationContext;
import de.jare.jsoncasted.validation.descriptor.ModelDescriptorValidator;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Lane-C structural rules for the descriptor's {@code generators} map (jc
 * {@code docs/concepts/generation-levels.md} §3, {@code docs/concepts/validation.md} §8): repo keys must
 * be one of the four level repos, generator keys must be non-blank, and one generator key must never
 * serve both an M2 repo (classes/interfaces → WHOLESALE) and an M1a repo (strategies/enums → MERGE) —
 * one generated file, one owner. Whether a key actually resolves to a generator set of the bundle is
 * enforced at resolver level ({@code GeneratorSets.require}), because Lane C sees only the descriptor.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorLevelRulesValidator implements ModelDescriptorValidator {

    public static final String UNKNOWN_REPO_KEY = "generator.unknownRepoKey";
    public static final String BLANK_KEY = "generator.blankKey";
    public static final String KEY_SERVES_BOTH_LEVELS = "generator.keyServesBothLevels";

    private static final Set<String> LEVEL_REPO_KEYS = Set.of("classes", "interfaces", "strategies", "enums");

    @Override
    public void validate(JsonModelDescriptor descriptor, DescriptorValidationContext context) {
        final Map<String, String> generators = descriptor.getGenerators();
        if (generators == null || generators.isEmpty()) {
            return;
        }
        final Map<String, String> ownerOfGeneratorKey = new HashMap<>();
        for (Map.Entry<String, String> e : generators.entrySet()) {
            final String repoKey = e.getKey();
            final String genKey = e.getValue();
            if (repoKey == null || !LEVEL_REPO_KEYS.contains(repoKey)) {
                context.error(UNKNOWN_REPO_KEY,
                        "generators map: unknown level repo key '" + repoKey + "' (expected one of "
                                + LEVEL_REPO_KEYS + ")", descriptor);
                continue;
            }
            if (genKey == null || genKey.isBlank()) {
                context.error(BLANK_KEY,
                        "generators map: blank generator key for level repo '" + repoKey + "'", descriptor);
                continue;
            }
            final String prevRepo = ownerOfGeneratorKey.putIfAbsent(genKey, repoKey);
            if (prevRepo != null && GeneratorEngine.modeOfRepoKey(prevRepo) != GeneratorEngine.modeOfRepoKey(repoKey)) {
                context.error(KEY_SERVES_BOTH_LEVELS,
                        "generators map: generator key '" + genKey + "' serves both '" + prevRepo + "' ("
                                + GeneratorEngine.modeOfRepoKey(prevRepo) + ") and '" + repoKey + "' ("
                                + GeneratorEngine.modeOfRepoKey(repoKey) + ") — one generated file, one owner; "
                                + "M2 (WHOLESALE) and M1a (MERGE) never share a generator key",
                        descriptor);
            } else if (prevRepo != null) {
                // same level, two repos sharing one generator set — legal (e.g. classes + interfaces → m2-pojo)
                ownerOfGeneratorKey.put(genKey, prevRepo);
            }
        }
    }
}
