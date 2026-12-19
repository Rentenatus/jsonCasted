/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

/**
 * Purpose/signature of a calculator (generator-as-model.md §5): recorded at registration on the
 * calculator itself, so signature and implementation can never mismatch. The engine checks the
 * argument type against the signature before calculating.
 *
 * @author Janusch Rentenatus
 */
public enum CalculatorSignature {

    /** String in, String out — the current string modifiers (UpperKebab, Snake, …). */
    STRING_TO_STRING,
    /** Set in, set out — opaque custom-set transform (op=CALC with a registered set calculator). */
    SET_TO_SET,
    /** Set in, set out with a SQL-WHERE query as the transform definition (op=SQL). */
    SQL_SET_TO_SET,
    /** One string operand in, boolean out — predicate calculators such as EXISTS. */
    STR_TO_BOOL,
    /** Two string operands in, boolean out — lexicographic/string comparisons (EQ, NE, MATCHES, …). */
    STR_STR_TO_BOOL,
    /** Two operands in, compared as numbers, boolean out — numeric comparisons (GT_NUM, …). */
    STR_NUM_TO_BOOL,
    /** A whole expression string in, boolean out — the EXPR sugar calculator. */
    STRING_TO_BOOL,
    /** Two string operands in, string out — e.g. the LLM calculator (system prompt + user prompt). */
    STR_STR_TO_STR
}
