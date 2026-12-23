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
 * Cycle policy of the DEPSORT set op (generator-as-model.md §5): ERROR (default) fails the run
 * with a GenException naming the cycle; IGNORE cuts the closing edge, records a warning and
 * treats the back-edge as absent.
 *
 * @author Janusch Rentenatus
 */
public enum OnCycle implements JsonEnumTemplate {

    ERROR(0, "ERROR", "error"),
    IGNORE(1, "IGNORE", "ignore");

    private static final OnCycle[] VALUES_ARRAY = new OnCycle[]{ERROR, IGNORE};

    public static final List<OnCycle> VALUES = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    private final int value;
    private final String name;
    private final String literal;

    OnCycle(int value, String name, String literal) {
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

    public static OnCycle getByName(String name) {
        if (name == null) {
            return null;
        }
        for (OnCycle c : VALUES_ARRAY) {
            if (c.name.equalsIgnoreCase(name) || c.literal.equals(name)) {
                return c;
            }
        }
        return null;
    }
}
