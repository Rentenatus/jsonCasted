/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import java.util.ArrayList;
import java.util.List;

/**
 * Template node for an inner loop (generator-as-model.md §1, ForEach): iterates a context path
 * (e.g. {@code fields}, {@code constructorParams}, {@code enumLiterals}) and emits the body once
 * per element, binding the inner-loop variable. The Acceleo {@code [for]} equivalent as a tree node.
 *
 * @author Janusch Rentenatus
 */
public class ForEachNode implements TemplateNode {

    private String path;
    private List<TemplateNode> body = new ArrayList<>();

    public ForEachNode() {
        // JSON reflect construction.
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public List<TemplateNode> getBody() {
        return body;
    }

    public void setBody(List<TemplateNode> body) {
        this.body = body;
    }
}
