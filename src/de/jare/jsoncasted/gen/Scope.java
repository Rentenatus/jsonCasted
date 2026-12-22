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
 * What a rule's outer loop iterates (generator-as-model.md §2): MODEL = once per generator set,
 * TYPE = once per own modeled type (default), PACKAGE = once per repo node of the four repo trees.
 *
 * @author Janusch Rentenatus
 */
public enum Scope implements JsonEnumTemplate {

    MODEL(0, "MODEL", "model"),
    TYPE(1, "TYPE", "type"),
    PACKAGE(2, "PACKAGE", "package"),
    REPO(3, "REPO", "repo");

    private static final Scope[] VALUES_ARRAY = new Scope[]{MODEL, TYPE, PACKAGE, REPO};

    public static final List<Scope> VALUES = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    private final int value;
    private final String name;
    private final String literal;

    Scope(int value, String name, String literal) {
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

    public static Scope getByName(String name) {
        if (name == null) {
            return null;
        }
        for (Scope s : VALUES_ARRAY) {
            if (s.name.equalsIgnoreCase(name) || s.literal.equals(name)) {
                return s;
            }
        }
        return null;
    }
}
