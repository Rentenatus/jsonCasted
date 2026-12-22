/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.util.ArrayList;
import java.util.List;

/**
 * Layer-1 tokenizer of the Java Lite parser (concept: jc docs/concepts/lite-parse-model.md §4):
 * splits source into tokens while correctly skipping string literals, char literals, text blocks
 * and comments — the classic Layer-1 traps. Comments are NOT skipped silently: they are collected
 * as {@link Comment} regions so the parser can attach them as {@code leadingComments} fields.
 * Literals become LITERAL tokens (content kept, but the signature parser never inspects them).
 *
 * @author Janusch Rentenatus
 */
final class JavaLiteTokenizer {

    enum Kind {
        IDENT, SYMBOL, LITERAL, EOF
    }

    record Token(Kind kind, int start, int end) {
        String text(String src) {
            return src.substring(start, end);
        }
    }

    record Comment(int start, int end, boolean line) {
        String text(String src) {
            return src.substring(start, end);
        }
    }

    record Result(List<Token> tokens, List<Comment> comments) {
    }

    private final String src;
    private int pos;

    private JavaLiteTokenizer(String src) {
        this.src = src;
    }

    static Result tokenize(String src) {
        return new JavaLiteTokenizer(src).run();
    }

    private Result run() {
        final List<Token> tokens = new ArrayList<>();
        final List<Comment> comments = new ArrayList<>();
        final int n = src.length();
        while (pos < n) {
            final char c = src.charAt(pos);
            if (Character.isWhitespace(c)) {
                pos++;
                continue;
            }
            if (c == '/' && pos + 1 < n && src.charAt(pos + 1) == '/') {
                final int start = pos;
                while (pos < n && src.charAt(pos) != '\n') {
                    pos++;
                }
                comments.add(new Comment(start, pos, true));
                continue;
            }
            if (c == '/' && pos + 1 < n && src.charAt(pos + 1) == '*') {
                final int start = pos;
                pos += 2;
                while (pos + 1 < n && !(src.charAt(pos) == '*' && src.charAt(pos + 1) == '/')) {
                    pos++;
                }
                pos = Math.min(pos + 2, n);
                comments.add(new Comment(start, pos, false));
                continue;
            }
            if (c == '"') {
                if (pos + 2 < n && src.charAt(pos + 1) == '"' && src.charAt(pos + 2) == '"') {
                    // text block
                    final int start = pos;
                    pos += 3;
                    while (pos + 2 < n && !(src.charAt(pos) == '"' && src.charAt(pos + 1) == '"' && src.charAt(pos + 2) == '"')) {
                        pos++;
                    }
                    pos = Math.min(pos + 3, n);
                    tokens.add(new Token(Kind.LITERAL, start, pos));
                } else {
                    final int start = pos;
                    pos++;
                    while (pos < n && src.charAt(pos) != '"') {
                        pos += src.charAt(pos) == '\\' ? 2 : 1;
                    }
                    pos = Math.min(pos + 1, n);
                    tokens.add(new Token(Kind.LITERAL, start, pos));
                }
                continue;
            }
            if (c == '\'') {
                final int start = pos;
                pos++;
                while (pos < n && src.charAt(pos) != '\'') {
                    pos += src.charAt(pos) == '\\' ? 2 : 1;
                }
                pos = Math.min(pos + 1, n);
                tokens.add(new Token(Kind.LITERAL, start, pos));
                continue;
            }
            if (Character.isJavaIdentifierStart(c)) {
                final int start = pos;
                while (pos < n && Character.isJavaIdentifierPart(src.charAt(pos))) {
                    pos++;
                }
                tokens.add(new Token(Kind.IDENT, start, pos));
                continue;
            }
            if (Character.isDigit(c)) {
                final int start = pos;
                while (pos < n && (Character.isJavaIdentifierPart(src.charAt(pos)) || src.charAt(pos) == '.')) {
                    pos++;
                }
                tokens.add(new Token(Kind.LITERAL, start, pos));
                continue;
            }
            // symbols: '...' and '->' as one token, everything else single char
            if (c == '.' && pos + 2 < n && src.charAt(pos + 1) == '.' && src.charAt(pos + 2) == '.') {
                tokens.add(new Token(Kind.SYMBOL, pos, pos + 3));
                pos += 3;
                continue;
            }
            if (c == '-' && pos + 1 < n && src.charAt(pos + 1) == '>') {
                tokens.add(new Token(Kind.SYMBOL, pos, pos + 2));
                pos += 2;
                continue;
            }
            tokens.add(new Token(Kind.SYMBOL, pos, pos + 1));
            pos++;
        }
        tokens.add(new Token(Kind.EOF, n, n));
        return new Result(tokens, comments);
    }
}
