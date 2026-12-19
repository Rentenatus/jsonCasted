/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * Expression sugar for a condition tree (generator-as-model.md §5): a single expression string,
 * e.g. {@code "type.visibility == PUBLIC &amp;&amp; fields.size > 0"}. It is compiled by the
 * {@code EXPR} bool calculator (signature STRING_TO_BOOL) into the canonical tree of
 * And/Or/Not/PredicateCondition at evaluation time — the expression is just another calculator.
 * Syntax: {@code not/! > and/&& > or/||}, parentheses, {@code exists(path)},
 * {@code path op literal} with ops {@code == != < <= > >= matches contains}; literals are
 * 'strings', numbers, true/false/null or bare enum names. A bare numeric literal selects the
 * {@code *_NUM} (STR_NUM_TO_BOOL) calculator variant, quoted strings the lexicographic one;
 * {@code path != null} maps to EXISTS, {@code path == null} to not EXISTS.
 *
 * @author Janusch Rentenatus
 */
public class ExprCondition implements Condition {

    private String expr;

    public ExprCondition() {
        // JSON reflect construction.
    }

    public String getExpr() {
        return expr;
    }

    public void setExpr(String expr) {
        this.expr = expr;
    }
}
