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
 * Method or constructor signature of the Java Lite model. Layer 2 stops at the opening brace:
 * the body is carried as opaque {@link #bodyRaw} (without braces) plus its brace extent
 * ({@link #bodyStart}/{@link #bodyEnd}), printed verbatim, never parsed.
 *
 * @author Janusch Rentenatus
 */
public class MethodDecl {

    private boolean constructor;
    private List<String> modifiers = new ArrayList<>();
    private List<String> annotations = new ArrayList<>();
    private String typeParameters; // raw "<T extends X>", null when absent
    private String returnType;     // raw, null for constructors
    private String name;
    private List<ParamDecl> params = new ArrayList<>();
    private List<String> throwsNames = new ArrayList<>();
    private List<String> leadingComments = new ArrayList<>();
    private String trailingComment;
    private String bodyRaw;        // opaque method body without braces, null for abstract/interface methods
    private int signatureStart;
    private int bodyStart = -1;    // offset of '{'
    private int bodyEnd = -1;      // offset after matching '}'

    public LiteNodeKind kind() {
        return LiteNodeKind.METHOD_DECL;
    }

    public boolean isConstructor() {
        return constructor;
    }

    public void setConstructor(boolean constructor) {
        this.constructor = constructor;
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

    public String getTypeParameters() {
        return typeParameters;
    }

    public void setTypeParameters(String typeParameters) {
        this.typeParameters = typeParameters;
    }

    public String getReturnType() {
        return returnType;
    }

    public void setReturnType(String returnType) {
        this.returnType = returnType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<ParamDecl> getParams() {
        return params;
    }

    public void setParams(List<ParamDecl> params) {
        this.params = params;
    }

    public List<String> getThrowsNames() {
        return throwsNames;
    }

    public void setThrowsNames(List<String> throwsNames) {
        this.throwsNames = throwsNames;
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

    public String getBodyRaw() {
        return bodyRaw;
    }

    public void setBodyRaw(String bodyRaw) {
        this.bodyRaw = bodyRaw;
    }

    public int getSignatureStart() {
        return signatureStart;
    }

    public void setSignatureStart(int signatureStart) {
        this.signatureStart = signatureStart;
    }

    public int getBodyStart() {
        return bodyStart;
    }

    public void setBodyStart(int bodyStart) {
        this.bodyStart = bodyStart;
    }

    public int getBodyEnd() {
        return bodyEnd;
    }

    public void setBodyEnd(int bodyEnd) {
        this.bodyEnd = bodyEnd;
    }
}
