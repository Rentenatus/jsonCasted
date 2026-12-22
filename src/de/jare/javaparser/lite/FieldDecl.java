/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.util.ArrayList;
import java.util.List;

/**
 * Field declaration of the Java Lite model. Enum constants are fields with {@code type == null}.
 * The initializer is an opaque raw text ({@link #initializerRaw}), never parsed.
 *
 * @author Janusch Rentenatus
 */
public class FieldDecl {

    private List<String> modifiers = new ArrayList<>();
    private List<String> annotations = new ArrayList<>();
    private String type;           // null for enum constants
    private String name;
    private String initializerRaw; // opaque, null when absent
    private List<String> leadingComments = new ArrayList<>();
    private String trailingComment;
    private int offset;
    private TypeDecl anonymousClass; // structured body of a "new X() { ... }" initializer, null otherwise

    public LiteNodeKind kind() {
        return LiteNodeKind.FIELD_DECL;
    }

    public List<String> getModifiers() {
        return modifiers;
    }

    public void setModifiers(List<String> modifiers) {
        this.modifiers = modifiers;
    }

    public List<String> getAnnotations() {
        return annotations;
    }

    public void setAnnotations(List<String> annotations) {
        this.annotations = annotations;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getInitializerRaw() {
        return initializerRaw;
    }

    public void setInitializerRaw(String initializerRaw) {
        this.initializerRaw = initializerRaw;
    }

    public List<String> getLeadingComments() {
        return leadingComments;
    }

    public void setLeadingComments(List<String> leadingComments) {
        this.leadingComments = leadingComments;
    }

    /**
     * Raw slice (incl. the gap) of a trailing comment on the same line as this member's end,
     * e.g. {@code "   // note"} — printed verbatim after the member so it stays on its line even
     * when a new member is inserted after this one.
     */
    public String getTrailingComment() {
        return trailingComment;
    }

    public void setTrailingComment(String trailingComment) {
        this.trailingComment = trailingComment;
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = offset;
    }

    /**
     * @return the anonymous class body when this field's initializer is a {@code new X() { ... }}
     *         expression, parsed as its own TypeDecl (kind ANONYMOUS); null for plain initializers
     */
    public TypeDecl getAnonymousClass() {
        return anonymousClass;
    }

    public void setAnonymousClass(TypeDecl anonymousClass) {
        this.anonymousClass = anonymousClass;
    }
}
