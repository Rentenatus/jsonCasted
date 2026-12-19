/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * One generator of a rule (generator-as-model.md §1, §3): ordered contributions to one artifact.
 * The generated file is the concatenation of all generators of the (type, kind) in order; a
 * generator with a fileName override emits its own file instead.
 *
 * @author Janusch Rentenatus
 */
public class Generator {

    private String name;
    private Condition guard;
    private String fileName;
    private Boolean allowLlm;
    private TemplateNode body;

    public Generator() {
        // JSON reflect construction.
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Condition getGuard() {
        return guard;
    }

    public void setGuard(Condition guard) {
        this.guard = guard;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public Boolean getAllowLlm() {
        return allowLlm;
    }

    public void setAllowLlm(Boolean allowLlm) {
        this.allowLlm = allowLlm;
    }

    public TemplateNode getBody() {
        return body;
    }

    public void setBody(TemplateNode body) {
        this.body = body;
    }
}
