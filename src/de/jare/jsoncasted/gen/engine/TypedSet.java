/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import java.util.List;

/**
 * A custom set bound in the generator context: every set is really a {@code Set<T>} — the declared
 * element type travels with the items (generator-as-model.md §5, type safety at generation time).
 *
 * @author Janusch Rentenatus
 */
public final class TypedSet {

    private final String elementType;
    private final List<?> items;

    public TypedSet(String elementType, List<?> items) {
        this.elementType = elementType;
        this.items = items;
    }

    public String getElementType() {
        return elementType;
    }

    public List<?> getItems() {
        return items;
    }
}
