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
 * Comparison operator of a {@link CompareCondition}.
 *
 * @author Janusch Rentenatus
 */
public enum CompareOp implements JsonEnumTemplate {

    EQ(0, "EQ", "=="),
    NE(1, "NE", "!="),
    LT(2, "LT", "<"),
    LE(3, "LE", "<="),
    GT(4, "GT", ">"),
    GE(5, "GE", ">="),
    MATCHES(6, "MATCHES", "matches"),
    CONTAINS(7, "CONTAINS", "contains");

    private static final CompareOp[] VALUES_ARRAY = new CompareOp[]{EQ, NE, LT, LE, GT, GE, MATCHES, CONTAINS};

    public static final List<CompareOp> VALUES = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    private final int value;
    private final String name;
    private final String literal;

    CompareOp(int value, String name, String literal) {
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

    public static CompareOp getByName(String name) {
        if (name == null) {
            return null;
        }
        for (CompareOp op : VALUES_ARRAY) {
            if (op.name.equalsIgnoreCase(name) || op.literal.equals(name)) {
                return op;
            }
        }
        return null;
    }
}
