/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import de.jare.jsoncasted.gen.CompareOp;
import de.jare.jsoncasted.gen.engine.GenException;
import java.util.List;
import java.util.function.Function;

/**
 * Default boolean calculators (generator-as-model.md §5), all registered by
 * {@link DefaultCalculators#registerAll}: {@code EXISTS} (STR_TO_BOOL) plus for every
 * {@link CompareOp} a lexicographic STR_STR_TO_BOOL variant ({@code EQ NE LT LE GT GE MATCHES
 * CONTAINS}) and, for the ordering/equality ops, a numeric STR_NUM_TO_BOOL variant
 * ({@code EQ_NUM NE_NUM LT_NUM LE_NUM GT_NUM GE_NUM}). {@code EXPR} (STRING_TO_BOOL) compiles an
 * expression string via {@link ExprParser} and evaluates the resulting canonical tree — expression
 * sugar is just another calculator.
 *
 * @author Janusch Rentenatus
 */
public final class DefaultBoolCalculators {

    private DefaultBoolCalculators() {
    }

    public static void registerAll(CalculatorRegistry registry) {
        registry.registerBoolCalculator(new BoolCalculator() {
            @Override
            public String getName() {
                return "EXISTS";
            }

            @Override
            public CalculatorSignature getSignature() {
                return CalculatorSignature.STR_TO_BOOL;
            }

            @Override
            public boolean calculate(List<String> operands, Function<String, Object> pathResolver) {
                return pathResolver.apply(operands.get(0)) != null;
            }
        });
        for (CompareOp op : CompareOp.VALUES) {
            registry.registerBoolCalculator(stringCalc(op));
            if (op == CompareOp.EQ || op == CompareOp.NE || op == CompareOp.LT || op == CompareOp.LE
                    || op == CompareOp.GT || op == CompareOp.GE) {
                registry.registerBoolCalculator(numericCalc(op));
            }
        }
        registry.registerBoolCalculator(new BoolCalculator() {
            @Override
            public String getName() {
                return "NONEMPTY";
            }

            @Override
            public CalculatorSignature getSignature() {
                return CalculatorSignature.STR_TO_BOOL;
            }

            @Override
            public boolean calculate(List<String> operands, Function<String, Object> pathResolver) {
                final Object v = pathResolver.apply(operands.get(0));
                if (v == null) {
                    return false;
                }
                if (v instanceof java.util.Collection<?> c) {
                    return !c.isEmpty();
                }
                if (v instanceof java.util.Map<?, ?> m) {
                    return !m.isEmpty();
                }
                if (v.getClass().isArray()) {
                    return java.lang.reflect.Array.getLength(v) > 0;
                }
                return !String.valueOf(v).isBlank();
            }
        });
        registry.registerBoolCalculator(new ExprBoolCalculator(registry));
    }

    private static BoolCalculator stringCalc(CompareOp op) {
        return new BoolCalculator() {
            @Override
            public String getName() {
                return op.getName();
            }

            @Override
            public CalculatorSignature getSignature() {
                return CalculatorSignature.STR_STR_TO_BOOL;
            }

            @Override
            public boolean calculate(List<String> operands, Function<String, Object> pathResolver) {
                final String left = operands.get(0);
                final String right = operands.get(1);
                return switch (op) {
                    case EQ -> left.compareTo(right) == 0;
                    case NE -> left.compareTo(right) != 0;
                    case LT -> left.compareTo(right) < 0;
                    case LE -> left.compareTo(right) <= 0;
                    case GT -> left.compareTo(right) > 0;
                    case GE -> left.compareTo(right) >= 0;
                    case MATCHES -> left.matches(right);
                    case CONTAINS -> left.contains(right);
                };
            }
        };
    }

    private static BoolCalculator numericCalc(CompareOp op) {
        return new BoolCalculator() {
            @Override
            public String getName() {
                return op.getName() + "_NUM";
            }

            @Override
            public CalculatorSignature getSignature() {
                return CalculatorSignature.STR_NUM_TO_BOOL;
            }

            @Override
            public boolean calculate(List<String> operands, Function<String, Object> pathResolver) {
                final double left = parseNum(operands.get(0), op);
                final double right = parseNum(operands.get(1), op);
                final int c = Double.compare(left, right);
                return switch (op) {
                    case EQ -> c == 0;
                    case NE -> c != 0;
                    case LT -> c < 0;
                    case LE -> c <= 0;
                    case GT -> c > 0;
                    case GE -> c >= 0;
                    default -> throw new GenException("calculator " + getName() + " does not apply to " + op);
                };
            }

            private static double parseNum(String s, CompareOp op) {
                try {
                    return Double.parseDouble(s);
                } catch (NumberFormatException e) {
                    throw new GenException("calculator " + op.getName() + "_NUM needs numeric operands, got '" + s + "'");
                }
            }
        };
    }

    /** the EXPR sugar: expression string in, compiled to the canonical condition tree and evaluated. */
    private static final class ExprBoolCalculator implements BoolCalculator {
        private final CalculatorRegistry registry;

        ExprBoolCalculator(CalculatorRegistry registry) {
            this.registry = registry;
        }

        @Override
        public String getName() {
            return "EXPR";
        }

        @Override
        public CalculatorSignature getSignature() {
            return CalculatorSignature.STRING_TO_BOOL;
        }

        @Override
        public boolean calculate(List<String> operands, Function<String, Object> pathResolver) {
            return PredicateEval.eval(ExprParser.parse(operands.get(0)), pathResolver, registry);
        }
    }
}
