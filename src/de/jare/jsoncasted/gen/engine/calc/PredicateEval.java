/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import de.jare.jsoncasted.gen.AndCondition;
import de.jare.jsoncasted.gen.Condition;
import de.jare.jsoncasted.gen.ExprCondition;
import de.jare.jsoncasted.gen.NotCondition;
import de.jare.jsoncasted.gen.OrCondition;
import de.jare.jsoncasted.gen.PredicateCondition;
import de.jare.jsoncasted.gen.engine.GenException;
import java.util.List;
import java.util.function.Function;

/**
 * Evaluates a condition tree against a path resolver (generator-as-model.md §5). And/Or/Not are
 * the structural boolean combinators; the leaves are {@link PredicateCondition} (a named
 * {@link BoolCalculator}, operands built per signature) and {@link ExprCondition} (delegated to the
 * {@code EXPR} calculator). Used both by the engine (resolver over the {@code GenContext}) and by
 * the {@code EXPR} calculator itself (resolver over the same context), so hand-written trees and
 * expression sugar share exactly one evaluation semantics.
 *
 * @author Janusch Rentenatus
 */
public final class PredicateEval {

    private PredicateEval() {
    }

    public static boolean eval(Condition condition, Function<String, Object> pathResolver, CalculatorRegistry registry) {
        if (condition == null) {
            return true;
        }
        if (condition instanceof AndCondition and) {
            for (Condition c : and.getOperands()) {
                if (!eval(c, pathResolver, registry)) {
                    return false;
                }
            }
            return true;
        }
        if (condition instanceof OrCondition or) {
            for (Condition c : or.getOperands()) {
                if (eval(c, pathResolver, registry)) {
                    return true;
                }
            }
            return false;
        }
        if (condition instanceof NotCondition not) {
            return !eval(not.getOperand(), pathResolver, registry);
        }
        if (condition instanceof ExprCondition expr) {
            final BoolCalculator calc = registry.getBoolCalculator("EXPR");
            if (calc.getSignature() != CalculatorSignature.STRING_TO_BOOL) {
                throw new GenException("calculator EXPR must have signature STRING_TO_BOOL but has " + calc.getSignature());
            }
            return calc.calculate(List.of(expr.getExpr()), pathResolver);
        }
        if (condition instanceof PredicateCondition pred) {
            final BoolCalculator calc = registry.getBoolCalculator(pred.getCalc());
            if (pred.getPath() == null || pred.getPath().isBlank()) {
                throw new GenException("predicate with calculator " + calc.getName() + " needs a path");
            }
            return switch (calc.getSignature()) {
                case STR_TO_BOOL -> calc.calculate(List.of(pred.getPath()), pathResolver);
                case STR_STR_TO_BOOL, STR_NUM_TO_BOOL -> {
                    final Object left = pathResolver.apply(pred.getPath());
                    if (left == null) {
                        throw new GenException("unresolved context path '${" + pred.getPath() + "}'");
                    }
                    if (pred.getValue() == null) {
                        throw new GenException("predicate '" + pred.getPath() + "' with calculator " + calc.getName()
                                + " needs a value");
                    }
                    yield calc.calculate(List.of(stringify(left), pred.getValue()), pathResolver);
                }
                default -> throw new GenException("calculator " + calc.getName() + " has signature "
                        + calc.getSignature() + ", not usable as a two-operand predicate");
            };
        }
        throw new GenException("unknown condition: " + condition.getClass().getName());
    }

    public static String stringify(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Enum<?> e) {
            return e.name();
        }
        return String.valueOf(value);
    }
}
