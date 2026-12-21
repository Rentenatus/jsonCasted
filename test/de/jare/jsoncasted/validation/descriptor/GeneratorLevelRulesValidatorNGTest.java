/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor;

import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.validation.descriptor.descdefault.GeneratorLevelRulesValidator;
import java.util.HashMap;
import java.util.Map;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the Lane-C generation-level rules (jc generation-levels.md §3, validation.md §8): unknown
 * level repo keys and blank generator keys are ERRORs; one generator key serving both an M2 repo and
 * an M1a repo violates the one-file-one-owner disjointness; sharing a key within one level (classes +
 * interfaces) is legal.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorLevelRulesValidatorNGTest {

    public static class A {
        public String title;
    }

    private static JsonModelDescriptor model() {
        final JsonModel m = new JsonModel("genRules");
        m.addBasicModel();
        m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        return m.describe();
    }

    private static boolean hasCode(JsonModelDescriptor d, String code) {
        return new DescriptorValidationRunner().validate(d).getDiagnostics().stream()
                .anyMatch(x -> code.equals(x.getCode()));
    }

    @Test
    public void noGeneratorsMapMeansNoGenerationRuleDiagnostics() {
        assertFalse(hasCode(model(), GeneratorLevelRulesValidator.UNKNOWN_REPO_KEY));
        assertFalse(hasCode(model(), GeneratorLevelRulesValidator.BLANK_KEY));
        assertFalse(hasCode(model(), GeneratorLevelRulesValidator.KEY_SERVES_BOTH_LEVELS));
    }

    @Test
    public void unknownRepoKeyAndBlankKeyAreErrors() {
        final JsonModelDescriptor d = model();
        final Map<String, String> gens = new HashMap<>();
        gens.put("bogus", "m2");
        gens.put("classes", "  ");
        d.setGenerators(gens);
        assertTrue(hasCode(d, GeneratorLevelRulesValidator.UNKNOWN_REPO_KEY));
        assertTrue(hasCode(d, GeneratorLevelRulesValidator.BLANK_KEY));
    }

    @Test
    public void oneKeyServingBothLevelsIsAnError() {
        final JsonModelDescriptor d = model();
        d.setGenerators(new HashMap<>(Map.of("classes", "shared", "strategies", "shared")));
        assertTrue(hasCode(d, GeneratorLevelRulesValidator.KEY_SERVES_BOTH_LEVELS),
                "M2 + M1a sharing one generator key violates disjointness");
    }

    @Test
    public void sharingWithinOneLevelIsLegal() {
        final JsonModelDescriptor d = model();
        d.setGenerators(new HashMap<>(Map.of("classes", "m2-pojo", "interfaces", "m2-pojo",
                "strategies", "m1a", "enums", "m1a")));
        assertFalse(hasCode(d, GeneratorLevelRulesValidator.KEY_SERVES_BOTH_LEVELS));
        assertFalse(hasCode(d, GeneratorLevelRulesValidator.UNKNOWN_REPO_KEY));
        assertFalse(hasCode(d, GeneratorLevelRulesValidator.BLANK_KEY));
    }
}
