/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

/**
 * Kinds of the Java Lite parse model (concept: jc docs/concepts/lite-parse-model.md). Deliberately
 * its own enum — the jc {@code de.jare.jsoncasted.diff.NodeKind} of the JSON tree is NOT extended;
 * the shared seam with the diff/edit layers is the node interface, not the kind enum.
 *
 * <p>Layer 2 of REWRITE Lite: declarations only, method bodies are opaque {@code bodyRaw} blobs with
 * brace extents. Layer 1 (brace matching with recovery) surfaces as {@link #ERROR} nodes.</p>
 *
 * @author Janusch Rentenatus
 */
public enum LiteNodeKind {

    /** Root: one Java source file. */
    COMPILATION_UNIT,
    /** {@code package a.b;} declaration. */
    PACKAGE_DECL,
    /** {@code import a.b.C;} declaration. */
    IMPORT_DECL,
    /** class / interface / enum / record / annotation type declaration. */
    TYPE_DECL,
    /** Method or constructor signature; body is opaque. */
    METHOD_DECL,
    /** Field declaration (enum constants included, with null type). */
    FIELD_DECL,
    /** Formal parameter of a method/constructor signature. */
    PARAM_DECL,
    /** Recovery node: parse error with position, message and raw text of the defective section. */
    ERROR
}
