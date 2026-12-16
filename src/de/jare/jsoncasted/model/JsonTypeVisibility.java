/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Visibility of a type in a model (dependent-models.md §3): is the type exportable/referenceable from other models?
 *
 * <ul>
 * <li>{@link #PUBLIC} — visible in the repo, potentially exportable (importable into other models).</li>
 * <li>{@link #PROTECTED} — internal to the model (the default); only for submodules/child models.</li>
 * </ul>
 *
 * @author Janusch Rentenatus
 */
public enum JsonTypeVisibility implements JsonEnumTemplate {

    /**
     * Visible in the repo, potentially exportable.
     */
    PUBLIC(0, "PUBLIC", "public"),
    /**
     * Internal to the model (the default).
     */
    PROTECTED(1, "PROTECTED", "protected");

    /**
     * Internal array of all enumerators.
     */
    private static final JsonTypeVisibility[] VALUES_ARRAY = new JsonTypeVisibility[]{
        PUBLIC, PROTECTED
    };

    /**
     * Public unmodifiable list of all enumerators.
     */
    public static final List<JsonTypeVisibility> VALUES
            = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    /**
     * Returns the enumerator with the specified name or literal (case-insensitive).
     *
     * Used by JsonEnumByNameBuilder (model description files).
     *
     * @param name the name or literal as string.
     * @return matching enumerator, or {@code null} if none found
     */
    public static JsonTypeVisibility getByName(String name) {
        if (name == null) {
            return null;
        }
        for (JsonTypeVisibility value : VALUES_ARRAY) {
            if (value.getName().equalsIgnoreCase(name) || value.getLiteral().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return null;
    }

    /**
     * Returns the map of literal strings to names of all enumerators.
     *
     * Used by JsonEnumByNameBuilder.permittedValues (model description files).
     *
     * @return a map literal to name
     */
    public static Map<String, String> getLiteralToName() {
        final LinkedHashMap<String, String> ret = new LinkedHashMap<>();
        for (JsonTypeVisibility val : VALUES_ARRAY) {
            ret.put(val.getLiteral(), val.getName());
        }
        return ret;
    }

    public static JsonTypeVisibility fromBoolean(boolean isPublic) {
        return isPublic ? PUBLIC : PROTECTED;
    }

    public static boolean isPublic(JsonTypeVisibility visibility) {
        return visibility == PUBLIC;
    }

    public static boolean isProtected(JsonTypeVisibility visibility) {
        return visibility == PROTECTED;
    }

    public static JsonTypeVisibility fromString(String str) {
        if (str == null) {
            return null;
        }
        switch (str.toLowerCase()) {
            case "public":
                return PUBLIC;
            case "protected":
                return PROTECTED;
            default:
                throw new IllegalArgumentException("Unknown visibility: " + str);
        }
    }

    // --- Internal fields ---
    private final int value;
    private final String name;
    private final String literal;

    /**
     * Private constructor for enum constants.
     */
    private JsonTypeVisibility(int value, String name, String literal) {
        this.value = value;
        this.name = name;
        this.literal = literal;
    }

    /**
     * @return integer value of the enumerator
     */
    public int getValue() {
        return value;
    }

    /**
     * @return name of the enumerator
     */
    @Override
    public String getName() {
        return name;
    }

    /**
     * @return literal string of the enumerator
     */
    @Override
    public String getLiteral() {
        return literal;
    }
}
