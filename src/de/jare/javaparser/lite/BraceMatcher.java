/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import de.jare.javaparser.lite.JavaLiteTokenizer.Kind;
import de.jare.javaparser.lite.JavaLiteTokenizer.Token;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * Layer-1 brace matching with the indentation heuristic (concept: jc docs/concepts/lite-parse-model.md
 * §4): in well-formatted sources the closing {@code }} sits at the same indentation as the line that
 * opened the block, so a {@code }} prefers the innermost open brace with equal line indent — not
 * blindly the stack top. That resolves a forgotten {@code }} mid-block (e.g. inside an {@code if}):
 * the blocks above the matched one are implicitly closed and reported as suspected-missing-brace
 * mismatches. Fallback stays stack-top, so wrapped header lines ({@code if (a &&\n    b) {}}) still
 * match correctly. Tabs expand to 4 columns. Deterministic — runs before any stochastic candidate.
 *
 * @author Janusch Rentenatus
 */
final class BraceMatcher {

    /** One brace-matching mismatch: an open token, the close token it (phantom-)matched, and a message. */
    record Mismatch(int openToken, int closeToken, String message) {
    }

    record Result(int[] match, List<Mismatch> mismatches) {
    }

    private BraceMatcher() {
    }

    static Result match(List<Token> tokens, String src) {
        final int[] match = new int[tokens.size()];
        Arrays.fill(match, -1);
        final List<Mismatch> mismatches = new ArrayList<>();
        final int[] lineStarts = lineStarts(src);
        final Deque<Integer> stack = new ArrayDeque<>(); // token indices of open '{'
        for (int i = 0; i < tokens.size(); i++) {
            final Token t = tokens.get(i);
            if (t.kind() != Kind.SYMBOL) {
                continue;
            }
            final String s = src.substring(t.start(), t.end());
            if (s.equals("{")) {
                stack.push(i);
            } else if (s.equals("}")) {
                if (stack.isEmpty()) {
                    mismatches.add(new Mismatch(-1, i, "unmatched '}' at offset " + t.start()
                            + " (line indent " + indentAt(src, lineStarts, t.start()) + ")"));
                    continue;
                }
                final int curIndent = indentAt(src, lineStarts, t.start());
                int chosen = -1;
                for (int open : stack) { // iteration order: top first
                    if (indentAt(src, lineStarts, tokens.get(open).start()) == curIndent) {
                        chosen = open;
                        break;
                    }
                }
                if (chosen == -1) {
                    // fallback: stack top. Silent on purpose — a wrapped header line
                    // (`if (a &&\n    b) {`) legitimately has a deeper opener indent, so an
                    // indent difference alone is NOT a reliable error signal here; real problems
                    // surface via the exact-match phantom closes or the EOF unclosed check
                    chosen = stack.peek();
                }
                while (!stack.isEmpty()) {
                    final int open = stack.pop();
                    match[open] = i;
                    if (open == chosen) {
                        match[i] = open;
                        break;
                    }
                    mismatches.add(new Mismatch(open, i, "block opened at offset " + tokens.get(open).start()
                            + " (line indent " + indentAt(src, lineStarts, tokens.get(open).start())
                            + ") implicitly closed by '}' at offset " + t.start() + " — suspected missing '}'"));
                }
            }
        }
        while (!stack.isEmpty()) {
            final int open = stack.pop();
            mismatches.add(new Mismatch(open, -1, "unclosed '{' at offset " + tokens.get(open).start()
                    + " (line indent " + indentAt(src, lineStarts, tokens.get(open).start())
                    + ") — suspected missing '}' at end of file"));
        }
        return new Result(match, mismatches);
    }

    private static int[] lineStarts(String src) {
        final List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < src.length(); i++) {
            if (src.charAt(i) == '\n') {
                starts.add(i + 1);
            }
        }
        final int[] result = new int[starts.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = starts.get(i);
        }
        return result;
    }

    /** Indent width (tabs = 4 columns) of the line containing {@code offset}: column of its first non-ws char. */
    static int indentAt(String src, int[] lineStarts, int offset) {
        int line = Arrays.binarySearch(lineStarts, offset);
        if (line < 0) {
            line = -line - 2;
        }
        final int lineStart = lineStarts[Math.max(0, line)];
        int indent = 0;
        for (int i = lineStart; i < src.length() && src.charAt(i) != '\n'; i++) {
            final char c = src.charAt(i);
            if (c == '\t') {
                indent += 4;
            } else if (c == ' ') {
                indent++;
            } else {
                break;
            }
        }
        return indent;
    }
}
