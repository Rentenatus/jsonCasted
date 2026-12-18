/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * A predicate leaf of a condition tree (generator-as-model.md §5): a context path compared by a
 * named boolean calculator from the registry, e.g. {@code {path: "type.visibility", calc: "EQ",
 * value: "PUBLIC"}} or {@code {path: "fields.size", calc: "GT_NUM", value: "0"}}. The calculator's
 * signature decides the semantics: STR_STR_TO_BOOL (lexicographic), STR_NUM_TO_BOOL (numeric) or
 * STR_TO_BOOL (single operand, e.g. {@code calc: "EXISTS"} — the path is resolved by the
 * calculator itself, null means "not existing"). {@code value} is a literal (quoted strings in
 * expr sugar); dynamic values go on the path side, e.g. {@code userParam101 == 'PUBLIC'}.
 *
 * @author Janusch Rentenatus
 */
public class PredicateCondition implements Condition {

    private String path;
    private String calc;
    private String value;

    public PredicateCondition() {
        // JSON reflect construction.
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getCalc() {
        return calc;
    }

    public void setCalc(String calc) {
        this.calc = calc;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}
