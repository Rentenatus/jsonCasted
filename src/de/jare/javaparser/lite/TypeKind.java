/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import de.jare.jsoncasted.model.JsonEnumTemplate;

/**
 * Kind of a type declaration in the Java Lite parse model.
 *
 * @author Janusch Rentenatus
 */
public enum TypeKind implements JsonEnumTemplate {

    CLASS("class"),
    INTERFACE("interface"),
    ENUM("enum"),
    RECORD("record"),
    ANNOTATION_TYPE("@interface"),

    /** Anonymous class body of a {@code new X() { ... }} expression (field initializers). */
    ANONYMOUS("anonymous");

    private static final TypeKind[] VALUES_ARRAY = new TypeKind[]{CLASS, INTERFACE, ENUM, RECORD, ANNOTATION_TYPE, ANONYMOUS};

    public static final java.util.List<TypeKind> VALUES = java.util.Collections.unmodifiableList(java.util.Arrays.asList(VALUES_ARRAY));

    private final String literal;

    TypeKind(String literal) {
        this.literal = literal;
    }

    @Override
    public String getLiteral() {
        return literal;
    }

    @Override
    public String getName() {
        return name();
    }

    @Override
    public String toString() {
        return literal;
    }
}
