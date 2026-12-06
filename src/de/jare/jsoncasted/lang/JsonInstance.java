/* <copyright>
 * Copyright (C) 2022 Janusch Rentenatus & Thomas Weber 
 * Copyright (c) 2025, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.lang;

import java.util.HashMap;

/**
 * The JsonInstance class represents a generic JSON object structure. It extends HashMap to store key-value pairs
 * dynamically with type safety.
 *
 * @author Janusch Rentenatus
 *
 * @param <T> The expected type of JSON values.
 */
public class JsonInstance<T> extends HashMap<String, T> {

    /**
     * Type name prefix of the raw map wrapper: a JsonMap type is named
     * {@code "de.jare.jsoncasted.lang.JsonInstance<elementType>"}.
     */
    public static final String WRAPPER_TYPE_PREFIX = "de.jare.jsoncasted.lang.JsonInstance<";

    /**
     * Checks whether the given type name is a raw map wrapper type ({@link #WRAPPER_TYPE_PREFIX}...).
     *
     * @param typeName the type name, may be null
     * @return true when the type name denotes a JsonInstance map wrapper
     */
    public static boolean isWrapperTypeName(String typeName) {
        return typeName != null && typeName.startsWith(WRAPPER_TYPE_PREFIX) && typeName.endsWith(">");
    }

    /**
     * Unwraps a raw map wrapper type name to the element type name.
     *
     * @param typeName the type name, may be null
     * @return the element type name, or {@code null} when the type is no JsonInstance wrapper
     */
    public static String unwrapElementTypeName(String typeName) {
        if (!isWrapperTypeName(typeName)) {
            return null;
        }
        return typeName.substring(WRAPPER_TYPE_PREFIX.length(), typeName.length() - 1);
    }

    /**
     * Stores an object in the JSON structure, casting it to the expected type.
     *
     * @param key The name of the JSON property.
     * @param value The value to store, cast to type T.
     */
    public void putObject(String key, Object value) {
        super.put(key, (T) value);
    }
}
