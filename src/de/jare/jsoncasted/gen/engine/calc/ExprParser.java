/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import de.jare.jsoncasted.gen.AndCondition;
import de.jare.jsoncasted.gen.Condition;
import de.jare.jsoncasted.gen.NotCondition;
import de.jare.jsoncasted.gen.OrCondition;
import de.jare.jsoncasted.gen.PredicateCondition;
import de.jare.jsoncasted.gen.engine.GenException;
import java.util.ArrayList;
import java.util.List;

/**
 * Compiles an {@code EXPR} condition string (generator-as-model.md §5) into the canonical
 * condition tree of And/Or/Not + {@link PredicateCondition} — expression sugar is just another
 * calculator, there is no second evaluation semantics. Grammar (precedence low→high):
 * {@code or/||} → {@code and/&&} → {@code not/!} → primary; primary is {@code ( expr )},
 * {@code exists(path)} or {@code path op literal}. Ops: {@code == != < <= > >= matches contains}
 * (also single {@code =}). Literals: {@code 'str'}/{@code "str"}, numbers, {@code true false
 * null}, bare words (enum names). A bare numeric literal with a comparison/equality op selects
 * the {@code *_NUM} (STR_NUM_TO_BOOL) calculator variant; quoted strings and everything else use
 * the lexicographic (STR_STR_TO_BOOL) one. {@code path != null} maps to EXISTS, {@code path ==
 * null} to not EXISTS.
 *
 * @author Janusch Rentenatus
 */
public final class ExprParser {

    private ExprParser() {
    }

    public static Condition parse(String expr) {
        if (expr == null || expr.isBlank()) {
            throw new GenException("empty expression");
        }
        final Parser p = new Parser(expr);
        final Condition c = p.parseOr();
        p.skipWs();
        if (!p.atEnd()) {
            throw p.error("unexpected trailing input");
        }
        return c;
    }

    /** a parsed literal: text plus whether it was quoted (quoted strings never count as numeric). */
    private record Literal(String text, boolean quoted) {
    }

    private static final class Parser {
        private final String s;
        private int pos;

        Parser(String s) {
            this.s = s;
        }

        GenException error(String msg) {
            return new GenException("expr syntax error at " + pos + " in '" + s + "': " + msg);
        }

        boolean atEnd() {
            return pos >= s.length();
        }

        void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
                pos++;
            }
        }

        private Condition parseOr() {
            Condition left = parseAnd();
            while (true) {
                skipWs();
                if (match("||") || matchWord("or")) {
                    final Condition right = parseAnd();
                    final OrCondition or = new OrCondition();
                    final List<Condition> ops = new ArrayList<>();
                    if (left instanceof OrCondition lo) {
                        ops.addAll(lo.getOperands());
                    } else {
                        ops.add(left);
                    }
                    ops.add(right);
                    or.setOperands(ops);
                    left = or;
                } else {
                    return left;
                }
            }
        }

        private Condition parseAnd() {
            Condition left = parseNot();
            while (true) {
                skipWs();
                if (match("&&") || matchWord("and")) {
                    final Condition right = parseNot();
                    final AndCondition and = new AndCondition();
                    final List<Condition> ops = new ArrayList<>();
                    if (left instanceof AndCondition la) {
                        ops.addAll(la.getOperands());
                    } else {
                        ops.add(left);
                    }
                    ops.add(right);
                    and.setOperands(ops);
                    left = and;
                } else {
                    return left;
                }
            }
        }

        private Condition parseNot() {
            skipWs();
            if (match("!") || matchWord("not")) {
                final NotCondition not = new NotCondition();
                not.setOperand(parseNot());
                return not;
            }
            return parsePrimary();
        }

        private Condition parsePrimary() {
            skipWs();
            if (match("(")) {
                final Condition inner = parseOr();
                skipWs();
                if (!match(")")) {
                    throw error("missing )");
                }
                return inner;
            }
            if (matchWord("exists")) {
                skipWs();
                if (!match("(")) {
                    throw error("exists needs (path)");
                }
                final String path = parsePath();
                skipWs();
                if (!match(")")) {
                    throw error("missing ) after exists(path)");
                }
                return predicate(path, "EXISTS", null);
            }
            final String path = parsePath();
            skipWs();
            final String op = parseOp();
            skipWs();
            final Literal literal = parseLiteral();
            return compare(path, op, literal);
        }

        private static Condition predicate(String path, String calc, String value) {
            final PredicateCondition p = new PredicateCondition();
            p.setPath(path);
            p.setCalc(calc);
            p.setValue(value);
            return p;
        }

        private static Condition compare(String path, String op, Literal literal) {
            if (!literal.quoted && "null".equals(literal.text)) {
                // path == null  →  not exists(path);   path != null  →  exists(path)
                final PredicateCondition exists = (PredicateCondition) predicate(path, "EXISTS", null);
                if ("==".equals(op) || "=".equals(op)) {
                    final NotCondition not = new NotCondition();
                    not.setOperand(exists);
                    return not;
                }
                if ("!=".equals(op)) {
                    return exists;
                }
                throw new GenException("expr: 'null' only comparable with == or !=, got '" + op + "'");
            }
            final String base = switch (op) {
                case "==", "=" -> "EQ";
                case "!=" -> "NE";
                case "<" -> "LT";
                case "<=" -> "LE";
                case ">" -> "GT";
                case ">=" -> "GE";
                case "matches" -> "MATCHES";
                case "contains" -> "CONTAINS";
                default -> throw new GenException("expr: unknown operator '" + op + "'");
            };
            // bare numeric literal + comparison/equality → STR_NUM_TO_BOOL variant; quoted strings
            // and matches/contains always stay lexicographic (STR_STR_TO_BOOL)
            final boolean numeric = !literal.quoted && isNumber(literal.text)
                    && !base.equals("MATCHES") && !base.equals("CONTAINS");
            final String calc = numeric ? base + "_NUM" : base;
            return predicate(path, calc, literal.text);
        }

        private static boolean isNumber(String literal) {
            if (literal == null || literal.isEmpty()) {
                return false;
            }
            try {
                Double.parseDouble(literal);
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }

        private String parsePath() {
            skipWs();
            final int start = pos;
            while (pos < s.length()) {
                final char c = s.charAt(pos);
                if (Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == '$') {
                    pos++;
                } else {
                    break;
                }
            }
            if (pos == start) {
                throw error("expected a context path");
            }
            return s.substring(start, pos);
        }

        private String parseOp() {
            for (String op : new String[]{"==", "!=", "<=", ">=", "<", ">", "=", "matches", "contains"}) {
                if (s.startsWith(op, pos)) {
                    // word ops must not be a prefix of a longer word
                    if (op.matches("[a-z]+")) {
                        final int end = pos + op.length();
                        if (end < s.length() && (Character.isLetterOrDigit(s.charAt(end)) || s.charAt(end) == '_')) {
                            continue;
                        }
                    }
                    pos += op.length();
                    return op;
                }
            }
            throw error("expected an operator (== != < <= > >= = matches contains)");
        }

        private Literal parseLiteral() {
            skipWs();
            if (pos >= s.length()) {
                throw error("expected a literal");
            }
            final char c = s.charAt(pos);
            if (c == '\'' || c == '"') {
                final int start = ++pos;
                while (pos < s.length() && s.charAt(pos) != c) {
                    pos++;
                }
                if (pos >= s.length()) {
                    throw error("unterminated string literal");
                }
                return new Literal(s.substring(start, pos++), true);
            }
            final int start = pos;
            while (pos < s.length()) {
                final char ch = s.charAt(pos);
                if (Character.isLetterOrDigit(ch) || ch == '_' || ch == '.' || ch == '-') {
                    pos++;
                } else {
                    break;
                }
            }
            if (pos == start) {
                throw error("expected a literal ('string', number, true/false/null, enum name)");
            }
            return new Literal(s.substring(start, pos), false);
        }

        private boolean match(String tok) {
            skipWs();
            if (s.startsWith(tok, pos)) {
                pos += tok.length();
                return true;
            }
            return false;
        }

        /** matches a word keyword only when not followed by a word char (so paths like "or ting" stay paths). */
        private boolean matchWord(String word) {
            skipWs();
            if (s.startsWith(word, pos)) {
                final int end = pos + word.length();
                if (end >= s.length() || !(Character.isLetterOrDigit(s.charAt(end)) || s.charAt(end) == '_')) {
                    pos = end;
                    return true;
                }
            }
            return false;
        }
    }
}
