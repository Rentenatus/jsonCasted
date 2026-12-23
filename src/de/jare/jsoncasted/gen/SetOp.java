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
 * How a custom set (SetDefNode) is computed from its source set (generator-as-model.md §5):
 * CALC = a registered set calculator (signature SET_TO_SET), SQL = a WHERE clause,
 * DEPSORT = dependency sort of the source set (searchGetter/dependencies/sortMode/traversal/onCycle).
 *
 * @author Janusch Rentenatus
 */
public enum SetOp implements JsonEnumTemplate {

    CALC(0, "CALC", "calc"),
    SQL(1, "SQL", "sql"),
    DEPSORT(2, "DEPSORT", "depsort");

    private static final SetOp[] VALUES_ARRAY = new SetOp[]{CALC, SQL, DEPSORT};

    public static final List<SetOp> VALUES = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    private final int value;
    private final String name;
    private final String literal;

    SetOp(int value, String name, String literal) {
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

    public static SetOp getByName(String name) {
        if (name == null) {
            return null;
        }
        for (SetOp op : VALUES_ARRAY) {
            if (op.name.equalsIgnoreCase(name) || op.literal.equals(name)) {
                return op;
            }
        }
        return null;
    }
}
