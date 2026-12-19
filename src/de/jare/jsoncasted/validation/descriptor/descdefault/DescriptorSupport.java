/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.validation.descriptor.descdefault;

import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import java.util.Set;

/**
 * Shared helpers of the descriptor core validators (Lane C).
 *
 * @author Janusch Rentenatus
 */
final class DescriptorSupport {

    /** Simple names of the basic model (JsonModel.addBasicModel): root Object plus box/primitive types. */
    static final Set<String> BASIC_NAMES = Set.of(
            "Object", "String", "Integer", "Long", "Float", "Double", "Boolean",
            "int", "long", "float", "double", "boolean");

    private DescriptorSupport() {
    }

    /**
     * Checks whether a type name denotes a basic/primitive/box type: either a basic simple name or a
     * described type flagged primitive.
     *
     * @param typeName the type name to check
     * @param described the resolved descriptor, may be null
     * @return true when the type is primitive/box/basic
     */
    static boolean isSimpleType(String typeName, JsonTypeDescriptor described) {
        if (typeName == null) {
            return false;
        }
        if (BASIC_NAMES.contains(typeName)) {
            return true;
        }
        return described != null && described.isPrimitive();
    }
}
