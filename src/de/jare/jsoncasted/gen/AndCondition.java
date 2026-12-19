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
 * Condition node: logical AND over the operand conditions.
 *
 * @author Janusch Rentenatus
 */
public class AndCondition implements Condition {

    private List<Condition> operands = new ArrayList<>();

    public AndCondition() {
        // JSON reflect construction.
    }

    public List<Condition> getOperands() {
        return operands;
    }

    public void setOperands(List<Condition> operands) {
        this.operands = operands;
    }
}
