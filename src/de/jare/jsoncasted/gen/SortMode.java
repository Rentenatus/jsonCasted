/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import de.jare.jsoncasted.model.JsonEnumTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Sort direction of the DEPSORT set op (generator-as-model.md §5): siblings inside a dependency
 * subtree are visited by ascending or descending subtree depth. ASC (default) puts independent
 * elements (depth 0) first, DESC puts the deepest dependents first.
 *
 * @author Janusch Rentenatus
 */
public enum SortMode implements JsonEnumTemplate {

    ASC(0, "ASC", "asc"),
    DESC(1, "DESC", "desc");

    private static final SortMode[] VALUES_ARRAY = new SortMode[]{ASC, DESC};

    public static final List<SortMode> VALUES = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    private final int value;
    private final String name;
    private final String literal;

    SortMode(int value, String name, String literal) {
        this.value = value;
        this.name = name;
        this.literal = literal;
    }

    public int getValue() {
        return value;
    }

    public String getName() {
        return name;
    }

    public String getLiteral() {
        return literal;
    }

    public static SortMode getByName(String name) {
        if (name == null) {
            return null;
        }
        for (SortMode m : VALUES_ARRAY) {
            if (m.name.equalsIgnoreCase(name) || m.literal.equals(name)) {
                return m;
            }
        }
        return null;
    }
}
