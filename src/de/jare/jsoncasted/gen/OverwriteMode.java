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
 * Output semantics of a regeneration run (generator-as-model.md §6): WHOLESALE overwrites
 * targetRoot deterministically, no merge, no user-code blocks. MERGE (M1a level repos:
 * strategies/enums, generation-levels.md §4/§6.2) is the structured 3-way merge with sidecar base —
 * the engine refuses MERGE with a GenException until the merge engine lands, so user-edited M1a
 * files are never silently overwritten.
 *
 * @author Janusch Rentenatus
 */
public enum OverwriteMode implements JsonEnumTemplate {

    WHOLESALE(0, "WHOLESALE", "wholesale"),
    MERGE(1, "MERGE", "merge");

    private static final OverwriteMode[] VALUES_ARRAY = new OverwriteMode[]{WHOLESALE, MERGE};

    public static final List<OverwriteMode> VALUES = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    private final int value;
    private final String name;
    private final String literal;

    OverwriteMode(int value, String name, String literal) {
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

    public static OverwriteMode getByName(String name) {
        if (name == null) {
            return null;
        }
        for (OverwriteMode m : VALUES_ARRAY) {
            if (m.name.equalsIgnoreCase(name) || m.literal.equals(name)) {
                return m;
            }
        }
        return null;
    }
}
