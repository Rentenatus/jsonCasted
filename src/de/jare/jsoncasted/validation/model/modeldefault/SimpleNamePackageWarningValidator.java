/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.model.modeldefault;

import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.validation.model.ModelValidator;
import de.jare.jsoncasted.validation.model.ValidationContext;

/**
 * Resilience warning for the builder-package fallback (package-tree.md §3.2): a type registered
 * under a <em>simple</em> name (no dot) whose builder cannot supply a Java class — e.g. a map builder
 * (its {@code getSingularClass()} throws {@code UnsupportedOperationException}, which
 * {@link JsonClass#builderSingularClass()} catches and turns into null) or a manual builder without a
 * class — cannot be placed under its real package in the repo tree. {@code describe()} then falls
 * back to the name as-is (default package {@code ""}); the type still works exactly as before. This
 * validator reports that fallback as a WARNING so the modeler knows the tree shows the default
 * package and can register the FQN explicitly if a package is intended.
 */
public class SimpleNamePackageWarningValidator implements ModelValidator {

    /** Diagnostic code for the simple-name-without-builder-package warning. */
    public static final String SIMPLE_NAME_NO_BUILDER_PACKAGE_CODE = "class.name.simple.no.builder.package";

    @Override
    public void validate(JsonModel model, ValidationContext context) {
        for (String key : model.classesKeySet()) {
            final JsonClass jc = model.getJsonClass(key); // own types only (externals filtered out)
            if (jc == null) {
                continue;
            }
            final String cName = jc.getcName();
            if (cName == null || cName.isBlank() || cName.contains(".")) {
                continue; // FQN — package comes from the name itself
            }
            if (jc.isBoxOrPrimitive() || "Object".equals(cName)) {
                continue; // basic/primitive types never enter the repo tree — no warning
            }
            if (jc.builderSingularClass() != null) {
                continue; // builder resolves the package — tree placement is correct
            }
            context.warning(SIMPLE_NAME_NO_BUILDER_PACKAGE_CODE,
                    "type '" + cName + "' is registered with a simple name but its builder provides no Java"
                            + " class (map builder or no reflective builder), so no package can be resolved from"
                            + " the builder; it lands in the default package of the repo tree. Register the FQN"
                            + " (e.g. newJsonReflect(X.class)) if it should live in a package.",
                    jc);
        }
    }
}
