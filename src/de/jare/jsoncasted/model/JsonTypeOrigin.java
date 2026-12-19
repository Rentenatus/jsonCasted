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
 * Origin of a type in a model (dependent-models.md §11, Clone-at-Import): where does this type entry come from?
 *
 * <ul>
 * <li>{@link #OWN} — the model declared this type itself (the default; not serialized).</li>
 * <li>{@link #EXTERNAL} — deep clone of a type that was PUBLIC in an imported model A (direct export or PUBLIC in the
 * transitive closure). Visible with structure, but never buildable and never re-exported by the importing
 * model.</li>
 * <li>{@link #DEEP_EXTERNAL} — deep clone of a type that came along in the transitive closure of an EXTERNAL type but
 * was PROTECTED in A. Purely structural: never buildable, never re-exported, not offered as a field type for own
 * classes.</li>
 * </ul>
 *
 * @author Janusch Rentenatus
 */
public enum JsonTypeOrigin implements JsonEnumTemplate {

    /**
     * Own type of the model (the default; not serialized).
     */
    OWN(0, "OWN", "own"),
    /**
     * Clone of a PUBLIC type of an imported model.
     */
    EXTERNAL(1, "EXTERNAL", "external"),
    /**
     * Clone of a PROTECTED type that came along in the transitive closure of an EXTERNAL type.
     */
    DEEP_EXTERNAL(2, "DEEP_EXTERNAL", "deep_external");

    /**
     * Internal array of all enumerators.
     */
    private static final JsonTypeOrigin[] VALUES_ARRAY = new JsonTypeOrigin[]{
        OWN, EXTERNAL, DEEP_EXTERNAL
    };

    /**
     * Public unmodifiable list of all enumerators.
     */
    public static final List<JsonTypeOrigin> VALUES
            = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    /**
     * Returns the enumerator with the specified name or literal (case-insensitive).
     *
     * Used by JsonEnumByNameBuilder (model description files).
     *
     * @param name the name or literal as string.
     * @return matching enumerator, or {@code null} if none found
     */
    public static JsonTypeOrigin getByName(String name) {
        if (name == null) {
            return null;
        }
        for (JsonTypeOrigin value : VALUES_ARRAY) {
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
        for (JsonTypeOrigin val : VALUES_ARRAY) {
            ret.put(val.getLiteral(), val.getName());
        }
        return ret;
    }

    /**
     * Effective check: is this entry an imported clone (EXTERNAL or DEEP_EXTERNAL)?
     *
     * @param origin the origin, {@code null} means OWN
     * @return {@code true} when the type is an external clone, not an own type.
     */
    public static boolean isExternal(JsonTypeOrigin origin) {
        return origin == EXTERNAL || origin == DEEP_EXTERNAL;
    }

    // --- Internal fields ---
    private final int value;
    private final String name;
    private final String literal;

    /**
     * Private constructor for enum constants.
     */
    private JsonTypeOrigin(int value, String name, String literal) {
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
