/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * Condition node: logical NOT over the operand condition.
 *
 * @author Janusch Rentenatus
 */
public class NotCondition implements Condition {

    private Condition operand;

    public NotCondition() {
        // JSON reflect construction.
    }

    public Condition getOperand() {
        return operand;
    }

    public void setOperand(Condition operand) {
        this.operand = operand;
    }
}
