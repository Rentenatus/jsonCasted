/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * Definition of a user parameter on a rule (generator-as-model.md §5), e.g.
 * {@code userParam101 = "${simpleName}Impl"}. The value is a template string evaluated exactly like
 * an Emit line — literal text components plus {@code ${...}} placeholders, including nested
 * calculator calls such as {@code ${UpperKebab(Snake(simpleName))}}. After evaluation the result is
 * bound into the rule context under {@code name}, so templates reference it as {@code ${name}}.
 * Params are evaluated in list order, so a later param may reference an earlier one.
 *
 * @author Janusch Rentenatus
 */
public class ParamDefNode {

    private String name;
    private String value;

    public ParamDefNode() {
        // JSON reflect construction.
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}
