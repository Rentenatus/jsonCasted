/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import java.util.List;
import java.util.function.Function;

/**
 * A boolean calculator: a named predicate with a signature from
 * {@link CalculatorSignature#STR_TO_BOOL}, {@link CalculatorSignature#STR_STR_TO_BOOL},
 * {@link CalculatorSignature#STR_NUM_TO_BOOL} or {@link CalculatorSignature#STRING_TO_BOOL}
 * (generator-as-model.md §5). The engine builds the operand list according to the signature and
 * hands over a path resolver, so calculators like {@code EXISTS} or {@code EXPR} can resolve
 * context paths themselves. The signature declares the arity (1 or 2 operands) and whether the
 * comparison is lexicographic ({@code STR_STR_TO_BOOL}) or numeric ({@code STR_NUM_TO_BOOL}).
 *
 * @author Janusch Rentenatus
 */
public interface BoolCalculator {

    String getName();

    CalculatorSignature getSignature();

    /**
     * @param operands     1 operand for STR_TO_BOOL / STRING_TO_BOOL, 2 for STR_STR_TO_BOOL / STR_NUM_TO_BOOL
     * @param pathResolver resolves a context path (e.g. {@code type.visibility}) to its value, null when unknown
     */
    boolean calculate(List<String> operands, Function<String, Object> pathResolver);
}
