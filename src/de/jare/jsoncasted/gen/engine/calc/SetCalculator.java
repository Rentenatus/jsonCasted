/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import java.util.List;

/**
 * A named set transform (signature {@link CalculatorSignature#SET_TO_SET}): maps a source set
 * to a result set, e.g. the built-in {@code SQL} calculator evaluating a {@code WHERE} clause per
 * element. Used by {@code SetDefNode} with {@code op = CALC}.
 *
 * @author Janusch Rentenatus
 */
public interface SetCalculator {

    /**
     * The name used in set definitions, e.g. {@code SQL}.
     *
     * @return the calculator name
     */
    String getName();

    /**
     * The purpose of this set calculator as its signature: {@link CalculatorSignature#SET_TO_SET}
     * (opaque transform) or {@link CalculatorSignature#SQL_SET_TO_SET} (WHERE-query transform).
     *
     * @return the signature
     */
    default CalculatorSignature getSignature() {
        return CalculatorSignature.SET_TO_SET;
    }

    /**
     * The element type (FQN or simple descriptor class name) this calculator accepts as input.
     *
     * @return the input element type
     */
    String getInType();

    /**
     * The element type of the result set.
     *
     * @return the output element type
     */
    String getOutType();

    /**
     * Applies the transform.
     *
     * @param input the source set
     * @param query the query string from the SetDefNode (e.g. the WHERE clause for SQL)
     * @return the result set
     */
    List<?> apply(List<?> input, String query);
}
