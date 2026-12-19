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
 * Template node for a conditional (generator-as-model.md §1, If): emits thenBody when the guard
 * condition holds, elseBody otherwise (optional).
 *
 * @author Janusch Rentenatus
 */
public class IfNode implements TemplateNode {

    private Condition condition;
    private List<TemplateNode> thenBody = new ArrayList<>();
    private List<TemplateNode> elseBody = new ArrayList<>();

    public IfNode() {
        // JSON reflect construction.
    }

    public Condition getCondition() {
        return condition;
    }

    public void setCondition(Condition condition) {
        this.condition = condition;
    }

    public List<TemplateNode> getThenBody() {
        return thenBody;
    }

    public void setThenBody(List<TemplateNode> thenBody) {
        this.thenBody = thenBody;
    }

    public List<TemplateNode> getElseBody() {
        return elseBody;
    }

    public void setElseBody(List<TemplateNode> elseBody) {
        this.elseBody = elseBody;
    }
}
