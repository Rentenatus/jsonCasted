/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.model;

import de.jare.impltest.lib.SharedBox;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonMap;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;

import de.jare.jsoncasted.validation.core.ValidationResult;
import de.jare.jsoncasted.validation.model.modeldefault.SimpleNamePackageWarningValidator;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the resilience fallback + warning for simple-named types whose builder cannot supply a
 * Java class (package-tree.md §3.2): the tree falls back to the name as-is (default package), and
 * {@link SimpleNamePackageWarningValidator} reports a WARNING, not an error.
 */
public class SimpleNamePackageWarningNGTest {

    private static List<ValidationDiagnostic> warnings(JsonModel model) {
        final ValidationResult<ValidationDiagnostic> result = new ValidationRunner().validate(model);
        return result.getDiagnostics().stream()
                .filter(d -> SimpleNamePackageWarningValidator.SIMPLE_NAME_NO_BUILDER_PACKAGE_CODE.equals(d.getCode()))
                .toList();
    }

    @Test
    public void simpleNameWithoutBuilderClassWarnsAndFallsBackToDefaultPackage() {
        final JsonModel m = new JsonModel("fallbackTest");
        m.addBasicModel();
        // a map-typed class with a simple name: JsonMapBuilder.getSingularClass() throws
        // UnsupportedOperationException -> caught, fallback to the name, WARNING expected
        @SuppressWarnings({"rawtypes", "unchecked"})
        final JsonMap map = new JsonMap("SimpleMap", (Class) de.jare.jsoncasted.lang.JsonInstance.class,
                m.getJsonClass("String"), de.jare.jsoncasted.model.JsonCollectionType.NONE);
        m.addClass(map);
        final List<ValidationDiagnostic> found = warnings(m);
        assertEquals(found.size(), 1, "exactly one warning: " + found);
        assertTrue(found.get(0).getMessage().contains("SimpleMap"), found.get(0).getMessage());
        // resilience: describe still works, type lands in the default package (root stays unnamed)
        final JsonModelDescriptor desc = m.describe();
        assertNotNull(desc.getType("SimpleMap"), "flat map keeps the simple name");
        assertEquals(desc.getClassesRepo().getRepoName(), "", "fallback: default package, root unnamed");
    }

    @Test
    public void simpleNameWithReflectBuilderHasNoWarning() {
        final JsonModel m = new JsonModel("builderPkgTest");
        m.addBasicModel();
        m.newJsonReflectIndividually(SharedBox.class, "SharedBox"); // builder resolves de.jare.impltest.lib
        assertTrue(warnings(m).isEmpty(), "builder-resolved package: no warning");
        assertEquals(m.describe().getClassesRepo().getRepoName(), "de.jare.impltest.lib");
    }

    @Test
    public void fqnTypeHasNoWarning() {
        final JsonModel m = new JsonModel("fqnTest");
        m.addBasicModel();
        m.newJsonReflectIndividually(SharedBox.class, "de.jare.impltest.lib.SharedBox");
        assertTrue(warnings(m).isEmpty(), "explicit FQN: no warning");
    }
}
