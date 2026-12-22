/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import de.jare.javaparser.lite.JavaLiteTokenizer.Comment;
import de.jare.javaparser.lite.JavaLiteTokenizer.Kind;
import de.jare.javaparser.lite.JavaLiteTokenizer.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Entry point of the Java Lite parser (concept: jc docs/concepts/lite-parse-model.md): Layer 1
 * tokenizing with literal/comment masking ({@link JavaLiteTokenizer}) + brace matching, Layer 2
 * signature scanning. Bodies are opaque {@code bodyRaw} blobs with brace extents. The parser NEVER
 * throws on syntax errors — it recovers into {@link ErrorNode}s and returns the partial model.
 *
 * @author Janusch Rentenatus
 */
public final class JavaLiteParserService {

    private static final Set<String> MODIFIERS = Set.of(
            "public", "private", "protected", "static", "abstract", "final", "sealed",
            "strictfp", "transient", "volatile", "synchronized", "native", "default");

    private static final Set<String> TYPE_KEYWORDS = Set.of("class", "interface", "enum", "record");

    private JavaLiteParserService() {
    }

    /**
     * Parses one Java source file into the lite signature model. Recovery: syntax errors become
     * {@link ErrorNode}s in the tree (unit level or the enclosing type), parsing continues at the
     * next sync point.
     *
     * @param source the raw Java source, not null
     * @return the lite compilation unit, never null; check {@link LiteCompilationUnit#getErrors()}
     *         and the per-type error lists for recovery nodes
     */
    public static LiteCompilationUnit parse(String source) {
        return new Parser(source).parseUnit();
    }

    /** Signals a local parse failure; the enclosing level catches it and recovers into an ErrorNode. */
    private static final class ParseFailure extends RuntimeException {
        ParseFailure(String message) {
            super(message);
        }
    }

    private static final class Parser {

        private final String src;
        private final List<Token> tokens;
        private final List<Comment> comments;
        private final BraceMatcher.Result brace;
        private int pos;
        private int consumedComments; // comments[0..consumedComments) are attached already
        private long steps;           // endless-loop guard: hard cap on token advances

        Parser(String src) {
            this.src = src;
            final JavaLiteTokenizer.Result res = JavaLiteTokenizer.tokenize(src);
            this.tokens = res.tokens();
            this.comments = res.comments();
            this.brace = BraceMatcher.match(tokens, src); // Layer 1: pure-nesting brace matching
        }

        // ------------------------------------------------------------------ helpers

        private Token peek() {
            return tokens.get(pos);
        }

        private Token peek(int ahead) {
            final int i = Math.min(pos + ahead, tokens.size() - 1);
            return tokens.get(i);
        }

        private boolean at(String text) {
            final Token t = peek();
            return t.kind() == Kind.SYMBOL && src.substring(t.start(), t.end()).equals(text);
        }

        private boolean atIdent(String word) {
            final Token t = peek();
            return t.kind() == Kind.IDENT && src.substring(t.start(), t.end()).equals(word);
        }

        private Token next() {
            // endless-loop guard: every loop in the parser advances via next(); a recovery path
            // that fails to advance trips this cap instead of spinning forever
            if (++steps > tokens.size() * 20L + 1000L) {
                throw new ParseFailure("parser guard: step limit exceeded (possible endless loop) at offset "
                        + peek().start());
            }
            final Token t = tokens.get(pos);
            if (t.kind() != Kind.EOF) {
                pos++;
            }
            return t;
        }

        private String text(Token t) {
            return src.substring(t.start(), t.end());
        }

        private String raw(int fromToken, int toTokenExclusive) {
            if (toTokenExclusive <= fromToken) {
                return ""; // empty region (e.g. initializer right before ';')
            }
            return src.substring(tokens.get(fromToken).start(), tokens.get(toTokenExclusive - 1).end());
        }

        private void expectSymbol(String s) {
            if (!at(s)) {
                throw new ParseFailure("expected '" + s + "' but found '" + describe(peek()) + "'");
            }
            next();
        }

        private String expectIdent() {
            final Token t = peek();
            if (t.kind() != Kind.IDENT) {
                throw new ParseFailure("expected identifier but found '" + describe(t) + "'");
            }
            return text(next());
        }

        private static String describe(Token t) {
            return t.kind() == Kind.EOF ? "<eof>" : t.kind() + "@" + t.start();
        }

        /** Attaches all comments ending at or before the given offset as leading comments. */
        private List<String> takeLeadingComments(int offset) {
            return takeLeadingComments(offset, -1, null);
        }

        /**
         * Attaches comments ending at or before the given offset as leading comments — EXCEPT a
         * comment starting on the same line as {@code prevEnd} (after it): that is a trailing comment
         * of {@code prevMember} and is stored there as the raw slice incl. the gap, so the printer can
         * keep it on its original line even when a member is inserted after prevMember.
         */
        private List<String> takeLeadingComments(int offset, int prevEnd, Object prevMember) {
            final List<String> result = new ArrayList<>();
            while (consumedComments < comments.size() && comments.get(consumedComments).end() <= offset) {
                final Comment c = comments.get(consumedComments);
                if (prevMember != null && prevEnd >= 0 && c.start() >= prevEnd && sameLine(prevEnd, c.start())) {
                    setTrailingComment(prevMember, src.substring(prevEnd, c.end()));
                } else {
                    result.add(c.text(src));
                }
                consumedComments++;
            }
            return result;
        }

        private boolean sameLine(int a, int b) {
            final int lo = Math.min(a, b);
            final int hi = Math.max(a, b);
            final int nlx = src.indexOf('\n', lo);
            return nlx == -1 || nlx >= hi;
        }

        private static void setTrailingComment(Object member, String rawSlice) {
            if (member instanceof FieldDecl f) {
                f.setTrailingComment(rawSlice);
            } else if (member instanceof MethodDecl m) {
                m.setTrailingComment(rawSlice);
            } else if (member instanceof TypeDecl t) {
                t.setTrailingComment(rawSlice);
            }
        }

        /**
         * Marks all comments starting before the given offset as consumed WITHOUT attaching them —
         * they lie inside an opaque body blob ({@code bodyRaw}) and must not re-attach to the next
         * declaration on reparse.
         */
        private void skipCommentsBefore(int offset) {
            while (consumedComments < comments.size() && comments.get(consumedComments).start() < offset) {
                consumedComments++;
            }
        }

        /** Skips a balanced {@code <...>} group starting at the current '<'; returns raw text. */
        private String balancedAngles() {
            expectSymbol("<");
            int depth = 1;
            final int from = pos - 1;
            while (depth > 0) {
                final Token t = peek();
                if (t.kind() == Kind.EOF) {
                    throw new ParseFailure("unbalanced '<'");
                }
                final String s = text(t);
                if (t.kind() == Kind.SYMBOL && s.equals("<")) {
                    depth++;
                } else if (t.kind() == Kind.SYMBOL && s.equals(">")) {
                    depth--;
                    if (depth == 0) {
                        next();
                        break;
                    }
                }
                next();
            }
            return raw(from, pos);
        }

        /** Skips a balanced group starting at the current opening symbol; returns raw text incl. both ends. */
        private String balanced(String open, String close) {
            expectSymbol(open);
            final int from = pos - 1;
            if (open.equals("{")) {
                // Layer 1: use the precomputed indent-aware match (phantom closes included);
                // unmatched → suspected missing '}' with position + line indent in the message
                final int to = brace.match()[from];
                if (to < 0) {
                    final Token t = tokens.get(from);
                    throw new ParseFailure("unclosed '{' at offset " + t.start() + " — suspected missing '}'");
                }
                pos = to + 1;
                return raw(from, pos);
            }
            int depth = 1;
            while (depth > 0) {
                final Token t = peek();
                if (t.kind() == Kind.EOF) {
                    throw new ParseFailure("unbalanced '" + open + "'");
                }
                final String s = text(t);
                if (t.kind() == Kind.SYMBOL && s.equals(open)) {
                    depth++;
                } else if (t.kind() == Kind.SYMBOL && s.equals(close)) {
                    depth--;
                    if (depth == 0) {
                        next();
                        return raw(from, pos);
                    }
                }
                next();
            }
            return raw(from, pos);
        }

        // ------------------------------------------------------------------ unit level

        LiteCompilationUnit parseUnit() {
            final LiteCompilationUnit unit = new LiteCompilationUnit();
            unit.setSourceText(src);
            unit.setStartOffset(0);
            unit.setEndOffset(src.length());
            try {
                if (atIdent("package")) {
                    next();
                    unit.setPackageName(readDottedName());
                    expectSymbol(";");
                }
                while (atIdent("import")) {
                    final Token start = next();
                    final ImportDecl imp = new ImportDecl();
                    imp.setOffset(start.start());
                    if (atIdent("static")) {
                        imp.setStaticImport(true);
                        next();
                    }
                    imp.setName(readDottedNameAllowStar());
                    expectSymbol(";");
                    unit.getImports().add(imp);
                }
                Object lastType = null;
                while (peek().kind() != Kind.EOF) {
                    if (at(";")) { // stray ';' between top-level types — skip
                        next();
                        continue;
                    }
                    final int prevEnd = pos > 0 ? tokens.get(pos - 1).end() : -1;
                    try {
                        lastType = parseTypeDecl(lastType, prevEnd);
                        unit.getTypes().add((TypeDecl) lastType);
                    } catch (ParseFailure f) {
                        final int start = peek().start();
                        final int before = pos;
                        skipToSync();
                        if (pos == before) {
                            next(); // guarantee progress, never spin on the same token
                        }
                        unit.getErrors().add(new ErrorNode(start, f.getMessage(), rawTextSince(start)));
                    }
                }
            } catch (ParseFailure f) {
                final int start = peek().start();
                final int before = pos;
                skipToSync();
                if (pos == before && peek().kind() != Kind.EOF) {
                    next();
                }
                unit.getErrors().add(new ErrorNode(start, f.getMessage(), rawTextSince(start)));
            }
            // Layer-1 brace mismatches (unmatched/unclosed braces) surface as unit-level ERROR nodes
            for (BraceMatcher.Mismatch m : brace.mismatches()) {
                final int offset = m.openToken() >= 0 ? tokens.get(m.openToken()).start() : tokens.get(m.closeToken()).start();
                unit.getErrors().add(new ErrorNode(offset, m.message(), ""));
            }
            return unit;
        }

        private String readDottedName() {
            final StringBuilder sb = new StringBuilder(expectIdent());
            while (at(".")) {
                next();
                sb.append('.').append(expectIdent());
            }
            return sb.toString();
        }

        private String readDottedNameAllowStar() {
            final StringBuilder sb = new StringBuilder(expectIdent());
            while (at(".")) {
                next();
                if (at("*")) {
                    next();
                    sb.append(".*");
                    break;
                }
                sb.append('.').append(expectIdent());
            }
            return sb.toString();
        }

        /**
         * Recovery sync: skips the defective region. Stops (consuming) at a ';' at outer depth, or at
         * the '}' that closes a brace opened inside the defective region; a '}' at outer depth is the
         * enclosing body's own closer and is left for the body loop.
         */
        private void skipToSync() {
            int all = 0;
            int braces = 0;
            while (peek().kind() != Kind.EOF) {
                final Token t = peek();
                final String s = text(t);
                if (t.kind() == Kind.SYMBOL) {
                    if (s.equals("{")) {
                        braces++;
                        all++;
                    } else if (s.equals("(") || s.equals("[")) {
                        all++;
                    } else if (s.equals("}")) {
                        if (braces == 0) {
                            return; // enclosing body's closer — not ours to consume
                        }
                        braces--;
                        all--;
                        next();
                        if (braces == 0) {
                            return; // the broken region's own brace is closed
                        }
                        continue;
                    } else if (s.equals(")") || s.equals("]")) {
                        all = Math.max(0, all - 1); // stray closer must not push depth below 0
                    } else if (s.equals(";") && all == 0) {
                        next();
                        return;
                    }
                }
                next();
            }
        }

        private String rawTextSince(int startOffset) {
            final int from = Math.max(startOffset, 0);
            final int to = Math.min(peek().kind() == Kind.EOF ? src.length() : peek().start(), src.length());
            return src.substring(from, Math.max(from, to));
        }

        // ------------------------------------------------------------------ type level

        private TypeDecl parseTypeDecl(Object lastMember, int prevEnd) {
            final int startOffset = peek().start();
            final TypeDecl type = new TypeDecl();
            type.setStartOffset(startOffset);
            type.setLeadingComments(takeLeadingComments(startOffset, prevEnd, lastMember));
            readModifiersAndAnnotations(type.getModifiers(), type.getAnnotations());

            if (at("@") && peek(1).kind() == Kind.IDENT && text(peek(1)).equals("interface")) {
                next(); // '@'
                next(); // 'interface'
                type.setKind(TypeKind.ANNOTATION_TYPE);
            } else {
                final String kw = expectIdent();
                switch (kw) {
                    case "class" -> type.setKind(TypeKind.CLASS);
                    case "interface" -> type.setKind(TypeKind.INTERFACE);
                    case "enum" -> type.setKind(TypeKind.ENUM);
                    case "record" -> type.setKind(TypeKind.RECORD);
                    default -> throw new ParseFailure("expected type keyword but found '" + kw + "'");
                }
            }
            type.setName(expectIdent());
            if (at("<")) {
                type.setTypeParameters(balancedAngles());
            }
            if (type.getKind() == TypeKind.RECORD && at("(")) {
                type.setHeaderParamsRaw(balanced("(", ")"));
            }
            // extends / implements / permits clauses until '{'
            while (!at("{") && peek().kind() != Kind.EOF) {
                if (atIdent("extends")) {
                    next();
                    type.setExtendsName(readTypeListRaw());
                } else if (atIdent("implements")) {
                    next();
                    for (String n : readTypeList()) {
                        type.getImplementsNames().add(n);
                    }
                } else if (atIdent("permits")) {
                    next();
                    readTypeListRaw(); // captured, not modeled in v1
                } else {
                    throw new ParseFailure("unexpected token in type header: '" + describe(peek()) + "'");
                }
            }
            expectSymbol("{");
            type.setBodyStart(peek().start() - 1);
            try {
                parseMembers(type);
                expectSymbol("}");
                type.setBodyEnd(peek().start());
            } catch (ParseFailure f) {
                // unbalanced body: keep the partial type, the error becomes a recovery node on the type
                final int start = peek().start();
                type.getErrors().add(new ErrorNode(start, f.getMessage(), rawTextSince(start)));
                type.setBodyEnd(src.length());
            }
            return type;
        }

        private List<String> readTypeList() {
            // readType (not readDottedName): implements/extends/throws entries may be generic
            // (e.g. implements Iterator<JsonItem>) — readDottedName would stop before '<'
            final List<String> result = new ArrayList<>();
            result.add(readType());
            while (at(",")) {
                next();
                result.add(readType());
            }
            return result;
        }

        private String readTypeListRaw() {
            final int from = pos;
            readTypeList();
            return raw(from, pos);
        }

        /** Reads modifiers and annotations into the given lists until the declaration proper starts. */
        private void readModifiersAndAnnotations(List<String> modifiers, List<String> annotations) {
            while (peek().kind() == Kind.IDENT && (MODIFIERS.contains(text(peek())) || isNonSealedAt(0))) {
                if (isNonSealedAt(0)) {
                    next(); // 'non'
                    next(); // '-'
                    next(); // 'sealed'
                    modifiers.add("non-sealed");
                } else {
                    modifiers.add(text(next()));
                }
            }
            while (at("@")) {
                final int from = pos;
                next(); // '@'
                expectIdent();
                while (at(".")) {
                    next();
                    expectIdent();
                }
                if (at("(")) {
                    balanced("(", ")"); // annotation arguments, raw
                }
                annotations.add(raw(from, pos));
            }
            // modifiers may follow annotations (e.g. @A public ...) — one more pass
            while (peek().kind() == Kind.IDENT && (MODIFIERS.contains(text(peek())) || isNonSealedAt(0))) {
                if (isNonSealedAt(0)) {
                    next(); next(); next();
                    modifiers.add("non-sealed");
                } else {
                    modifiers.add(text(next()));
                }
            }
        }

        // ------------------------------------------------------------------ member level

        private void parseMembers(TypeDecl type) {
            boolean enumConstantsAllowed = type.getKind() == TypeKind.ENUM;
            Object lastMember = null;
            while (!at("}") && peek().kind() != Kind.EOF) {
                if (at(";")) { // empty member declaration ('};' after a method) is legal Java — skip
                    next();
                    continue;
                }
                final int memberStart = peek().start();
                final int prevEnd = pos > 0 ? tokens.get(pos - 1).end() : -1;
                try {
                    if (isTypeStart()) {
                        lastMember = parseTypeDecl(lastMember, prevEnd);
                        type.getNestedTypes().add((TypeDecl) lastMember);
                        continue;
                    }
                    if (enumConstantsAllowed && peek().kind() == Kind.IDENT && !MODIFIERS.contains(text(peek()))
                            && (at2(",", 1) || at2(";", 1) || at2("(", 1) || at2("}", 1))) {
                        // enum constant: NAME followed by ',' ';' '(' or '}' — a dotted type
                        // (com.acme.Color RED;) is a regular field, not a constant
                        // enum constant: NAME or NAME(args)
                        final FieldDecl constant = new FieldDecl();
                        constant.setOffset(memberStart);
                        constant.setLeadingComments(takeLeadingComments(memberStart, prevEnd, lastMember));
                        constant.setName(expectIdent());
                        if (at("(")) {
                            constant.setInitializerRaw(balanced("(", ")"));
                            // comments inside the args stay in the raw text only — they must not
                            // re-attach as leading comments of the first body member
                            skipCommentsBefore(tokens.get(pos - 1).start());
                        }
                        if (at("{")) {
                            // enum constant with class body: A(args) { ... } — structured like an
                            // anonymous class (kind ANONYMOUS, name = constant name)
                            final TypeDecl body = new TypeDecl();
                            body.setKind(TypeKind.ANONYMOUS);
                            body.setName(constant.getName());
                            next(); // '{'
                            body.setBodyStart(tokens.get(pos - 1).start());
                            while (!at("}") && peek().kind() != Kind.EOF) {
                                parseMember(body, null, -1);
                            }
                            expectSymbol("}");
                            body.setBodyEnd(tokens.get(pos - 1).end());
                            constant.setAnonymousClass(body);
                        }
                        // comments inside constant args/body stay in the raw text only
                        skipCommentsBefore(tokens.get(pos - 1).start());
                        type.getFields().add(constant);
                        lastMember = constant;
                        if (at(",")) {
                            next();
                            continue;
                        }
                        if (at(";")) {
                            next();
                            enumConstantsAllowed = false;
                            continue;
                        }
                        if (at("}")) {
                            continue; // body loop ends
                        }
                        throw new ParseFailure("expected ',' or ';' after enum constant");
                    }
                    lastMember = parseMember(type, lastMember, prevEnd);
                } catch (ParseFailure f) {
                    final int start = memberStart;
                    final int before = pos;
                    skipToSync();
                    if (pos == before && peek().kind() != Kind.EOF) {
                        next(); // guarantee progress
                    }
                    type.getErrors().add(new ErrorNode(start, f.getMessage(), rawTextSince(start)));
                }
            }
            // comments between the last member and the closing '}' (or EOF): a same-line comment
            // becomes the trailing comment of the last member, own-line comments become closing comments
            final int closeStart = peek().kind() == Kind.EOF ? src.length() : peek().start();
            final int lastEnd = pos > 0 ? tokens.get(pos - 1).end() : -1;
            while (consumedComments < comments.size() && comments.get(consumedComments).end() <= closeStart) {
                final Comment c = comments.get(consumedComments);
                if (lastMember != null && c.start() >= lastEnd && sameLine(lastEnd, c.start())) {
                    setTrailingComment(lastMember, src.substring(lastEnd, c.end()));
                } else {
                    type.getClosingComments().add(c.text(src));
                }
                consumedComments++;
            }
        }

        private boolean isTypeStart() {
            if (at("@") && peek(1).kind() == Kind.IDENT && text(peek(1)).equals("interface")) {
                return true;
            }
            // modifiers/annotations may precede the keyword — look past them
            int i = 0;
            while (peek(i).kind() == Kind.IDENT && (MODIFIERS.contains(text(peek(i))) || isNonSealedAt(i))) {
                i += isNonSealedAt(i) ? 3 : 1;
            }
            if (at2("@", i)) {
                i++; // '@'
                i++; // annotation name (single ident)
                while (at2(".", i)) { // dotted annotation name: '.' ident
                    i += 2;
                }
                if (at2("(", i)) {
                    // skip balanced parens in lookahead
                    int depth = 0;
                    int j = i;
                    do {
                        if (at2("(", j)) {
                            depth++;
                        } else if (at2(")", j)) {
                            depth--;
                        }
                        j++;
                    } while (depth > 0 && peek(j).kind() != Kind.EOF);
                    i = j;
                }
                while (peek(i).kind() == Kind.IDENT && (MODIFIERS.contains(text(peek(i))) || isNonSealedAt(i))) {
                    i += isNonSealedAt(i) ? 3 : 1;
                }
            }
            return peek(i).kind() == Kind.IDENT && TYPE_KEYWORDS.contains(text(peek(i)));
        }

        /** True when a '(' appears before any ';', '=' or '{' at angle-bracket depth 0. */
        private boolean isMethodAhead() {
            int i = 0;
            int angle = 0;
            while (peek(i).kind() != Kind.EOF) {
                final Token t = peek(i);
                final String s = text(t);
                if (t.kind() == Kind.SYMBOL) {
                    if (s.equals("<")) {
                        angle++;
                    } else if (s.equals(">")) {
                        angle--;
                    } else if (angle == 0) {
                        if (s.equals("(")) {
                            return true;
                        }
                        if (s.equals(";") || s.equals("=") || s.equals("{")) {
                            return false;
                        }
                    }
                }
                i++;
            }
            return false;
        }

        /** True when the token at {@code ahead} starts a {@code non-sealed} modifier (non '-' sealed). */
        private boolean isNonSealedAt(int ahead) {
            return peek(ahead).kind() == Kind.IDENT && text(peek(ahead)).equals("non")
                    && at2("-", ahead + 1)
                    && peek(ahead + 2).kind() == Kind.IDENT && text(peek(ahead + 2)).equals("sealed");
        }

        private boolean at2(String s, int ahead) {
            final Token t = peek(ahead);
            return t.kind() == Kind.SYMBOL && src.substring(t.start(), t.end()).equals(s);
        }

        private Object parseMember(TypeDecl type, Object lastMember, int prevEnd) {
            final int startOffset = peek().start();
            final List<String> modifiers = new ArrayList<>();
            final List<String> annotations = new ArrayList<>();
            readModifiersAndAnnotations(modifiers, annotations);

            // static/instance initializer block: [static] '{' ... '}'
            if (at("{")) {
                final FieldDecl init = new FieldDecl();
                init.setOffset(startOffset);
                init.setLeadingComments(takeLeadingComments(startOffset, prevEnd, lastMember));
                init.setModifiers(modifiers);
                init.setName(modifiers.contains("static") ? "<static-init>" : "<init>");
                final int bodyStart = peek().start();
                final String block = balanced("{", "}");
                init.setInitializerRaw(block.substring(1, block.length() - 1));
                init.setOffset(bodyStart);
                skipCommentsBefore(tokens.get(pos - 1).end());
                type.getFields().add(init);
                return init;
            }

            // generic method: <T> ... — capture type params raw, then continue
            String typeParamsRaw = null;
            if (at("<")) {
                typeParamsRaw = balancedAngles();
            }

            // method vs constructor vs field by lookahead: a '(' at angle-depth 0 before any
            // ';', '=' or '{' means method/constructor (generic return types included)
            // compact constructor of a record: 'public Name { ... }' — no parens, so
            // isMethodAhead() would not fire; detect it by name == enclosing type + '{'
            if (type.getName() != null && peek().kind() == Kind.IDENT && text(peek()).equals(type.getName())
                    && at2("{", 1)) {
                final MethodDecl mc = parseCompactConstructor(startOffset, modifiers, annotations, lastMember, prevEnd);
                type.getMethods().add(mc);
                return mc;
            }

            if (isMethodAhead()) {
                final boolean ctor = peek().kind() == Kind.IDENT && at2("(", 1);
                final MethodDecl mm = parseMethod(startOffset, modifiers, annotations, typeParamsRaw, ctor,
                        lastMember, prevEnd);
                type.getMethods().add(mm);
                return mm;
            }

            // otherwise: field — read the type once (idents, dots, generics, arrays), then one or
            // more declarators: name (= init)? (',' name (= init)?)* ';'  (multi declarations int x, y;)
            final String fieldType = readType();
            boolean firstDeclarator = true;
            FieldDecl lastField = null;
            while (true) {
                final int nameOffset = peek().start();
                final String fieldName = expectIdent();
                String declaratorType = fieldType;
                while (at("[")) { // C-style array declarator: 'int array[]' → type 'int[]'
                    balanced("[", "]");
                    declaratorType += "[]";
                }
                final FieldDecl field = new FieldDecl();
                field.setOffset(firstDeclarator ? startOffset : nameOffset);
                field.setLeadingComments(firstDeclarator ? takeLeadingComments(startOffset, prevEnd, lastMember)
                        : new ArrayList<>());
                field.setModifiers(new ArrayList<>(modifiers));
                field.setAnnotations(new ArrayList<>(annotations));
                field.setType(declaratorType);
                field.setName(fieldName);
                if (at("=")) {
                    next();
                    if (atIdent("new")) {
                        parseAnonymousClassInitializer(field);
                    } else {
                        // stops at ',' or ';' at depth 0; consumes neither — the loop handles both
                        field.setInitializerRaw(readInitializerAtDepthZero());
                    }
                }
                type.getFields().add(field);
                lastField = field;
                firstDeclarator = false;
                if (at(",")) {
                    next();
                    continue;
                }
                skipCommentsBefore(peek().start()); // comments before the ';' (inside the initializer/anon
                // body) stay in the raw text only; a trailing comment AFTER the ';' is attached as this
                // field's trailing comment by the next member's takeLeadingComments
                expectSymbol(";");
                break;
            }
            return lastField;
        }

        /**
         * Parses a field initializer of the form {@code new X(args) { ...members... }} into
         * {@link FieldDecl#setAnonymousClass(TypeDecl)} — its own TypeDecl with kind ANONYMOUS,
         * extendsName=X, headerParamsRaw=args, members parsed structurally (recursive parseMember).
         * Without a class body ({@code new X(args)}) it falls back to the plain raw initializer.
         * The full raw text of the {@code new ... { ... }} expression stays in initializerRaw.
         */
        private void parseAnonymousClassInitializer(FieldDecl field) {
            final int from = pos;
            final int mark = pos;
            next(); // 'new'
            final String type = readType();
            String argsRaw = "";
            if (at("(")) {
                final String args = balanced("(", ")");
                argsRaw = args.substring(1, args.length() - 1);
                // comments inside the args stay in argsRaw only — not as leading comments of the first body member
                skipCommentsBefore(tokens.get(pos - 1).start());
            }
            // 'new X[]{...}' / 'new X[5]' is an ARRAY creation, not an anonymous class — the '{'
            // after a bracketed type is the array initializer (readType consumed the brackets)
            if (type.endsWith("]") || !at("{")) {
                pos = mark; // plain 'new X(...)' / array creation without class body — raw initializer
                field.setInitializerRaw(readInitializerAtDepthZero());
                return;
            }
            final TypeDecl anon = new TypeDecl();
            anon.setKind(TypeKind.ANONYMOUS);
            anon.setName(simpleNameOf(type));
            anon.setExtendsName(type);
            anon.setHeaderParamsRaw(argsRaw);
            anon.setStartOffset(tokens.get(from).start());
            next(); // '{'
            anon.setBodyStart(tokens.get(pos - 1).start());
            while (!at("}") && peek().kind() != Kind.EOF) {
                final int memberStart = peek().start();
                try {
                    parseMember(anon, null, -1); // anon body comments stay in the raw initializer only
                } catch (ParseFailure f) {
                    // keep the anonymous class structured: recover per member, like parseMembers
                    final int before = pos;
                    skipToSync();
                    if (pos == before && peek().kind() != Kind.EOF) {
                        next();
                    }
                    anon.getErrors().add(new ErrorNode(memberStart, f.getMessage(), rawTextSince(memberStart)));
                }
            }
            expectSymbol("}");
            anon.setBodyEnd(tokens.get(pos - 1).end());
            field.setAnonymousClass(anon);
            field.setInitializerRaw(raw(from, pos));
        }

        private static String simpleNameOf(String type) {
            String simple = type;
            final int dot = simple.lastIndexOf('.');
            if (dot >= 0) {
                simple = simple.substring(dot + 1);
            }
            final int angle = simple.indexOf('<');
            if (angle >= 0) {
                simple = simple.substring(0, angle);
            }
            return simple;
        }

        /** Compact record constructor: {@code public Name { ... }} — name already consumed by caller check. */
        private MethodDecl parseCompactConstructor(int startOffset, List<String> modifiers, List<String> annotations,
                Object lastMember, int prevEnd) {
            final MethodDecl m = new MethodDecl();
            m.setSignatureStart(startOffset);
            m.setLeadingComments(takeLeadingComments(startOffset, prevEnd, lastMember));
            m.setModifiers(modifiers);
            m.setAnnotations(annotations);
            m.setConstructor(true);
            m.setName(expectIdent()); // the record's own name
            // balanced() consumes the opening brace itself — do NOT expectSymbol("{") first
            final int bodyStart = peek().start();
            final String block = balanced("{", "}");
            m.setBodyStart(bodyStart);
            m.setBodyEnd(tokens.get(pos - 1).end());
            m.setBodyRaw(block.substring(1, block.length() - 1));
            skipCommentsBefore(m.getBodyEnd());
            return m;
        }

        private MethodDecl parseMethod(int startOffset, List<String> modifiers, List<String> annotations,
                String typeParamsRaw, boolean constructor, Object lastMember, int prevEnd) {
            final MethodDecl m = new MethodDecl();
            m.setSignatureStart(startOffset);
            m.setLeadingComments(takeLeadingComments(startOffset, prevEnd, lastMember));
            m.setModifiers(modifiers);
            m.setAnnotations(annotations);
            m.setTypeParameters(typeParamsRaw);
            m.setConstructor(constructor);
            if (constructor) {
                m.setName(expectIdent());
            } else {
                m.setReturnType(readType());
                m.setName(expectIdent());
            }
            expectSymbol("(");
            // params
            if (!at(")")) {
                do {
                    m.getParams().add(parseParam());
                } while (at(",") && next() != null);
            }
            expectSymbol(")");
            if (atIdent("throws")) {
                next();
                m.getThrowsNames().addAll(readTypeList());
            }
            if (at("{")) {
                final int bodyStart = peek().start();
                final String block = balanced("{", "}");
                m.setBodyStart(bodyStart);
                m.setBodyEnd(tokens.get(pos - 1).end()); // after the closing '}'
                m.setBodyRaw(block.substring(1, block.length() - 1));
                skipCommentsBefore(m.getBodyEnd()); // comments inside the body stay in bodyRaw only
            } else if (atIdent("default")) {
                next();
                m.setBodyRaw(readUntilSemicolonAtDepthZero());
                expectSymbol(";");
            } else {
                expectSymbol(";"); // abstract / interface method: no body
            }
            return m;
        }

        private ParamDecl parseParam() {
            final ParamDecl p = new ParamDecl();
            p.setOffset(peek().start());
            final List<String> annotations = new ArrayList<>();
            final List<String> mods = new ArrayList<>();
            readModifiersAndAnnotations(mods, annotations);
            if (mods.contains("final")) {
                p.setFinalModifier(true);
            }
            p.setAnnotations(annotations);
            String type = readType();
            if (at("...")) {
                next();
                p.setVarargs(true);
                type = type + "...";
            }
            final String name = expectIdent();
            while (at("[")) { // C-style array declarator: 'int array[]' param → type 'int[]'
                balanced("[", "]");
                type += "[]";
            }
            p.setType(type);
            p.setName(name);
            return p;
        }

        /** Reads a type reference: dotted idents with balanced generics and array brackets. */
        private String readType() {
            final int from = pos;
            expectIdent();
            while (at(".")) {
                next();
                expectIdent();
            }
            if (at("<")) {
                balancedAngles();
            }
            while (at("[")) {
                balanced("[", "]");
            }
            return raw(from, pos);
        }

        /**
         * Reads a field initializer up to the terminating ',' or ';' at depth 0 (parens/braces/brackets
         * tracked, so commas inside calls/arrays/lambdas do not terminate). Consumes NEITHER the ','
         * NOR the ';' — both stay for the multi-declarator loop of {@code parseMember}.
         */
        private String readInitializerAtDepthZero() {
            final int from = pos;
            int depth = 0;
            int angle = 0; // generic type arguments of 'new X<A, B>(...)' — commas inside must not terminate
            while (peek().kind() != Kind.EOF) {
                final Token t = peek();
                final String s = text(t);
                if (t.kind() == Kind.SYMBOL) {
                    if (s.equals("(") || s.equals("{") || s.equals("[")) {
                        depth++;
                    } else if (s.equals("<") && (angle > 0 || looksLikeGenericArgsAhead())) {
                        angle++;
                    } else if (s.equals(">") && angle > 0) {
                        angle--;
                    } else if (s.equals(")") || s.equals("]")) {
                        depth = Math.max(0, depth - 1); // stray closer must not push depth below 0
                    } else if (s.equals("}")) {
                        if (depth == 0) {
                            return raw(from, pos); // enclosing body's closer — not part of the initializer
                        }
                        depth--;
                    } else if (depth == 0 && angle == 0 && (s.equals(";") || s.equals(","))) {
                        return raw(from, pos);
                    }
                }
                next();
            }
            return pos > from ? raw(from, pos) : "";
        }

        /**
         * At a '&lt;' at the current position: true when a matching '&gt;' exists ahead (angle nesting)
         * and a '(' follows it — i.e. this is a generic constructor/method call {@code X&lt;A, B&gt;(...)},
         * not a comparison. Comparison operators bail out via ';', '{', '}', '=' or EOF.
         */
        private boolean looksLikeGenericArgsAhead() {
            int a = 0;
            for (int j = pos; j < tokens.size(); j++) {
                final Token t = tokens.get(j);
                if (t.kind() == Kind.EOF) {
                    return false;
                }
                if (t.kind() != Kind.SYMBOL) {
                    continue;
                }
                final String s = text(t);
                if (s.equals("<")) {
                    a++;
                } else if (s.equals(">")) {
                    a--;
                    if (a == 0) {
                        return j + 1 < tokens.size() && tokens.get(j + 1).kind() == Kind.SYMBOL
                                && text(tokens.get(j + 1)).equals("(");
                    }
                    if (a < 0) {
                        return false;
                    }
                } else if (s.equals(";") || s.equals("{") || s.equals("}") || s.equals("=")) {
                    return false;
                }
            }
            return false;
        }

        /** Reads raw text until a ';' at depth 0 (parens/braces/brackets tracked); consumes the ';'. */
        private String readUntilSemicolonAtDepthZero() {
            final int from = pos;
            int depth = 0;
            while (peek().kind() != Kind.EOF) {
                final Token t = peek();
                final String s = text(t);
                if (t.kind() == Kind.SYMBOL) {
                    if (s.equals("(") || s.equals("{") || s.equals("[")) {
                        depth++;
                    } else if (s.equals(")") || s.equals("}") || s.equals("]")) {
                        depth--;
                    } else if (s.equals(";") && depth == 0) {
                        final String r = raw(from, pos);
                        next();
                        return r;
                    }
                }
                next();
            }
            return pos > from ? raw(from, pos) : "";
        }
    }
}
