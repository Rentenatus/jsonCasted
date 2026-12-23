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
 * Traversal mode of the DEPSORT set op (generator-as-model.md §5): POST (default) emits a node
 * after its dependencies (dependency-first, natural for codegen), PRE emits a node before its
 * dependencies.
 *
 * @author Janusch Rentenatus
 */
public enum DepTraversal implements JsonEnumTemplate {

    POST(0, "POST", "post"),
    PRE(1, "PRE", "pre");

    private static final DepTraversal[] VALUES_ARRAY = new DepTraversal[]{POST, PRE};

    public static final List<DepTraversal> VALUES = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    private final int value;
    private final String name;
    private final String literal;

    DepTraversal(int value, String name, String literal) {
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

    public static DepTraversal getByName(String name) {
        if (name == null) {
            return null;
        }
        for (DepTraversal t : VALUES_ARRAY) {
            if (t.name.equalsIgnoreCase(name) || t.literal.equals(name)) {
                return t;
            }
        }
        return null;
    }
}
