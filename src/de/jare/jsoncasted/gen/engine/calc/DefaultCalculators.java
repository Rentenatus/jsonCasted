/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import de.jare.jsoncasted.gen.CompareOp;
import de.jare.jsoncasted.gen.engine.GenContext;
import de.jare.jsoncasted.gen.engine.GenException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Default calculator factory (generator-as-model.md §5): registers the usual string modifiers
 * ({@code UpperKebab}, {@code LowerKebab}, {@code Snake}, {@code UpperSnake}, {@code Camel},
 * {@code Upper}, {@code Lower}, {@code Capitalize}), the date/time calculators {@code now} and
 * {@code today} (input = DateTimeFormatter pattern, optional {@code |<zoneId>}) plus the
 * built-in set calculator {@code SQL} (a {@code WHERE <terms>} clause evaluated per element,
 * mapped onto the condition operators). All string calculators share
 * {@link CalculatorSignature#STRING_TO_STRING}; SQL has {@link CalculatorSignature#SET_TO_SET}.
 *
 * @author Janusch Rentenatus
 */
public final class DefaultCalculators {

    private DefaultCalculators() {
    }

    public static void registerAll(CalculatorRegistry registry) {
        registry.register(new AbstractStringCalc("UpperKebab") {
            @Override
            protected String apply(List<String> words) {
                return joinCapitalized(words, "");
            }
        });
        registry.register(new AbstractStringCalc("LowerKebab") {
            @Override
            protected String apply(List<String> words) {
                return String.join("-", lower(words));
            }
        });
        registry.register(new AbstractStringCalc("Snake") {
            @Override
            protected String apply(List<String> words) {
                return String.join("_", lower(words));
            }
        });
        registry.register(new AbstractStringCalc("UpperSnake") {
            @Override
            protected String apply(List<String> words) {
                return String.join("_", upper(words));
            }
        });
        registry.register(new AbstractStringCalc("Camel") {
            @Override
            protected String apply(List<String> words) {
                final String pascal = joinCapitalized(words, "");
                return pascal.isEmpty() ? pascal : Character.toLowerCase(pascal.charAt(0)) + pascal.substring(1);
            }
        });
        registry.register(new AbstractStringCalc("Upper") {
            @Override
            protected String apply(List<String> words) {
                return String.join("", upper(words));
            }
        });
        registry.register(new AbstractStringCalc("Lower") {
            @Override
            protected String apply(List<String> words) {
                return String.join("", lower(words));
            }
        });
        registry.register(new AbstractStringCalc("Capitalize") {
            @Override
            protected String apply(List<String> words) {
                final String joined = String.join("", lower(words));
                return joined.isEmpty() ? joined : Character.toUpperCase(joined.charAt(0)) + joined.substring(1);
            }
        });
        // raw-string calculators (no word splitting: the package dots must survive)
        registry.register(new GenCalculator() {
            @Override
            public String getName() {
                return "SimpleName";
            }

            @Override
            public Object calculate(Object input) {
                final String s = input == null ? "" : String.valueOf(input);
                final int dot = s.lastIndexOf('.');
                return dot < 0 ? s : s.substring(dot + 1);
            }
        });
        registry.register(new GenCalculator() {
            @Override
            public String getName() {
                return "VarName";
            }

            @Override
            public Object calculate(Object input) {
                final String s = input == null ? "" : String.valueOf(input);
                final int dot = s.lastIndexOf('.');
                final String simple = dot < 0 ? s : s.substring(dot + 1);
                return simple.isEmpty() ? simple : Character.toLowerCase(simple.charAt(0)) + simple.substring(1);
            }
        });
        registry.registerSetCalculator(new SqlWhereSetCalculator());
        registry.register(new NowCalculator(false));
        registry.register(new NowCalculator(true));
        registry.registerBiStringCalculator(new LlmCalculator(new OllamaLlmBackend()));
        DefaultBoolCalculators.registerAll(registry);
    }

    /**
     * Built-in string calculators {@code now} / {@code today}: the input string is a
     * {@link java.time.format.DateTimeFormatter} pattern, optionally followed by {@code |<zoneId>}
     * (e.g. {@code yyyy-MM-dd HH:mm|Europe/Berlin}); without a zone the system default is used.
     * {@code now} formats the current date-time, {@code today} the current date.
     */
    private static final class NowCalculator implements GenCalculator {
        private final boolean dateOnly;

        NowCalculator(boolean dateOnly) {
            this.dateOnly = dateOnly;
        }

        @Override
        public String getName() {
            return dateOnly ? "today" : "now";
        }

        @Override
        public CalculatorSignature getSignature() {
            return CalculatorSignature.STRING_TO_STRING;
        }

        @Override
        public Object calculate(Object input) {
            final String spec = input == null ? "" : String.valueOf(input);
            String pattern = spec;
            ZoneId zone = ZoneId.systemDefault();
            final int sep = spec.lastIndexOf('|');
            if (sep > 0) {
                pattern = spec.substring(0, sep);
                try {
                    zone = ZoneId.of(spec.substring(sep + 1).trim());
                } catch (DateTimeException e) {
                    throw new GenException("calculator " + getName() + ": '" + spec.substring(sep + 1)
                            + "' is not a zone id (expected <pattern>|<zoneId>, e.g. yyyy-MM-dd|Europe/Berlin)");
                }
            }
            final DateTimeFormatter formatter;
            try {
                formatter = DateTimeFormatter.ofPattern(pattern);
            } catch (IllegalArgumentException e) {
                throw new GenException("calculator " + getName() + ": '" + pattern + "' is not a valid"
                        + " DateTimeFormatter pattern: " + e.getMessage());
            }
            return dateOnly ? LocalDate.now(zone).format(formatter) : ZonedDateTime.now(zone).format(formatter);
        }
    }

    /** splits on non-alphanumerics and camelCase boundaries */
    static List<String> splitWords(String value) {
        final List<String> words = new ArrayList<>();
        if (value == null) {
            return words;
        }
        final StringBuilder cur = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            if (!Character.isLetterOrDigit(c)) {
                flush(cur, words);
                continue;
            }
            if (Character.isUpperCase(c) && cur.length() > 0) {
                flush(cur, words);
            }
            cur.append(c);
        }
        flush(cur, words);
        return words;
    }

    private static void flush(StringBuilder cur, List<String> words) {
        if (cur.length() > 0) {
            words.add(cur.toString());
            cur.setLength(0);
        }
    }

    private static List<String> lower(List<String> words) {
        final List<String> out = new ArrayList<>();
        for (String w : words) {
            out.add(w.toLowerCase(Locale.ROOT));
        }
        return out;
    }

    private static List<String> upper(List<String> words) {
        final List<String> out = new ArrayList<>();
        for (String w : words) {
            out.add(w.toUpperCase(Locale.ROOT));
        }
        return out;
    }

    private static String joinCapitalized(List<String> words, String sep) {
        final StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    private abstract static class AbstractStringCalc implements GenCalculator {
        private final String name;

        AbstractStringCalc(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Object calculate(Object input) {
            return apply(splitWords(input == null ? "" : String.valueOf(input)));
        }

        protected abstract String apply(List<String> words);
    }

    /**
     * Built-in set calculator {@code SQL}: a {@code WHERE <term> [AND <term>…]} clause, each term
     * {@code path op literal} with ops {@code = != < <= > >= matches contains}, evaluated per
     * element via the bean property resolution of {@link GenContext}.
     */
    public static final class SqlWhereSetCalculator implements SetCalculator {

        public static final String NAME = "SQL";

        @Override
        public String getName() {
            return NAME;
        }

        @Override
        public CalculatorSignature getSignature() {
            return CalculatorSignature.SQL_SET_TO_SET;
        }

        @Override
        public String getInType() {
            return "*"; // any element type
        }

        @Override
        public String getOutType() {
            return "*"; // filtering keeps the element type
        }

        @Override
        public List<?> apply(List<?> input, String query) {
            final List<Term> terms = parse(query);
            final List<Object> out = new ArrayList<>();
            for (Object item : input) {
                boolean holds = true;
                for (Term t : terms) {
                    if (!t.holds(item)) {
                        holds = false;
                        break;
                    }
                }
                if (holds) {
                    out.add(item);
                }
            }
            return out;
        }

        private static List<Term> parse(String query) {
            final String clause = query == null ? "" : query.trim();
            final String body = clause.regionMatches(true, 0, "WHERE", 0, 5) ? clause.substring(5).trim() : clause;
            final List<Term> out = new ArrayList<>();
            if (body.isBlank()) {
                return out;
            }
            for (String part : body.split("(?i)\\s+AND\\s+")) {
                out.add(Term.parse(part.trim()));
            }
            return out;
        }

        private static final class Term {
            final String path;
            final CompareOp op;
            final String literal;

            Term(String path, CompareOp op, String literal) {
                this.path = path;
                this.op = op;
                this.literal = literal;
            }

            static Term parse(String text) {
                final String[] ops = {"matches", "contains", "!=", "<=", ">=", "=", "<", ">"};
                for (String op : ops) {
                    final int idx = indexOfOp(text, op);
                    if (idx > 0) {
                        final String path = text.substring(0, idx).trim();
                        final String value = unquote(text.substring(idx + op.length()).trim());
                        return new Term(path, toCompareOp(op), value);
                    }
                }
                throw new IllegalArgumentException("cannot parse WHERE term: " + text);
            }

            private static int indexOfOp(String text, String op) {
                final int idx = text.indexOf(op);
                if (idx <= 0) {
                    return -1;
                }
                // avoid matching '=' inside '!=' etc: check preceding char
                if (op.equals("=") && idx > 0 && (text.charAt(idx - 1) == '!' || text.charAt(idx - 1) == '<' || text.charAt(idx - 1) == '>')) {
                    return -1;
                }
                return idx;
            }

            private static CompareOp toCompareOp(String op) {
                return switch (op) {
                    case "=" -> CompareOp.EQ;
                    case "!=" -> CompareOp.NE;
                    case "<" -> CompareOp.LT;
                    case "<=" -> CompareOp.LE;
                    case ">" -> CompareOp.GT;
                    case ">=" -> CompareOp.GE;
                    case "matches" -> CompareOp.MATCHES;
                    case "contains" -> CompareOp.CONTAINS;
                    default -> throw new IllegalArgumentException("unknown op " + op);
                };
            }

            private static String unquote(String v) {
                if (v.length() >= 2 && ((v.startsWith("'") && v.endsWith("'")) || (v.startsWith("\"") && v.endsWith("\"")))) {
                    return v.substring(1, v.length() - 1);
                }
                return v;
            }

            boolean holds(Object item) {
                final Object actual = GenContext.propertyOf(item, path);
                final Double aNum = asNumber(actual);
                final Double eNum = asNumber(literal);
                final int c = aNum != null && eNum != null
                        ? Double.compare(aNum, eNum)
                        : String.valueOf(actual).compareTo(literal);
                return switch (op) {
                    case EQ -> c == 0;
                    case NE -> c != 0;
                    case LT -> c < 0;
                    case LE -> c <= 0;
                    case GT -> c > 0;
                    case GE -> c >= 0;
                    case MATCHES -> String.valueOf(actual).matches(literal);
                    case CONTAINS -> String.valueOf(actual).contains(literal);
                };
            }

            private static Double asNumber(Object value) {
                if (value instanceof Number n) {
                    return n.doubleValue();
                }
                if (value instanceof String s) {
                    try {
                        return Double.parseDouble(s);
                    } catch (NumberFormatException e) {
                        return null;
                    }
                }
                return null;
            }
        }
    }
}
