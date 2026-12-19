/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

/**
 * A named string calculator usable in template placeholders as {@code ${Name(argPath)}}.
 *
 * @author Janusch Rentenatus
 */
public interface GenCalculator {

    /**
     * The name used in templates, e.g. {@code UpperKebab}.
     *
     * @return the calculator name
     */
    String getName();

    /**
     * The purpose of this calculator as its signature — always {@link CalculatorSignature#STRING_TO_STRING}.
     *
     * @return the signature
     */
    default CalculatorSignature getSignature() {
        return CalculatorSignature.STRING_TO_STRING;
    }

    /**
     * Calculates the result for the resolved argument value.
     *
     * @param input the resolved argument (String for STRING_TO_STRING)
     * @return the calculated output
     */
    Object calculate(Object input);
}
