/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model;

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
public enum JsonTypeOrigin {
    OWN,
    EXTERNAL,
    DEEP_EXTERNAL;

    /**
     * Returns the enumerator with the specified name.
     *
     * Used by JsonEnumByNameBuilder (model description files).
     *
     * @param name the name
     * @return matching enumerator, or {@code null} if none found
     */
    public static JsonTypeOrigin getByName(String name) {
        if (name == null) {
            return null;
        }
        for (JsonTypeOrigin value : values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return null;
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
}
