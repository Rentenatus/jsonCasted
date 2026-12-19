/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

/**
 * A two-operand string calculator with signature {@link CalculatorSignature#STR_STR_TO_STR},
 * called in templates as {@code ${Name(first, second)}} (multi-arg placeholder, top-level comma
 * split, each argument itself a placeholder expression). Prime example: the {@code LLM}
 * calculator — first = system prompt, second = user prompt (the flexible content, e.g. a
 * document collected into {@code userParam88}).
 *
 * @author Janusch Rentenatus
 */
public interface BiStringCalculator {

    String getName();

    CalculatorSignature getSignature();

    /**
     * @param first  first operand (already interpolated), e.g. the system prompt
     * @param second second operand (already interpolated), e.g. the user prompt
     * @return the result string
     */
    String calculate(String first, String second);
}
