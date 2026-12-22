/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Layer-3 usage query over a {@link LiteProject}: project-wide regex search over the RAW source texts
 * with comments and string/char literals MASKED OUT (masking via {@link JavaLiteTokenizer}, offsets
 * preserved, so hits keep file/line/offset of the original text). This is deliberately a FALLBACK
 * service (requirement docs/requirements/2026-12-22-requirement-lite-usage-query-fallback.md): it is
 * not a replacement for typed references (Spoon) — when the Spoon model cannot be built (broken
 * intermediate state, lenient load), this is the only usage search available.
 *
 * <p>Optional import filter: when {@code typeImportFilter} is given, only units in which
 * {@link LiteProject#resolveType(String, LiteCompilationUnit)} resolves that type are searched
 * (i.e. files that import or same-package the type).</p>
 */
public final class LiteUsageQuery {

    private LiteUsageQuery() {
    }

    /** One regex hit in the raw source of a unit. */
    public record UsageHit(String file, int line, int offset, String matchedText) {
    }

    /**
     * Searches all units of the project.
     *
     * @param project the lite project, not null
     * @param pattern the regex, applied to the masked text (comments/literals blanked)
     * @param typeImportFilter optional type name (simple or qualified); when non-null, only units
     *        resolving this type (exact FQN, same package, single-type import, unique simple name)
     *        are searched; null searches all units
     * @return the hits, sorted by file then offset, never null
     */
    public static List<UsageHit> search(LiteProject project, Pattern pattern, String typeImportFilter) {
        final List<UsageHit> hits = new ArrayList<>();
        if (project == null || pattern == null) {
            return hits;
        }
        for (LiteCompilationUnit unit : project.getUnits()) {
            if (typeImportFilter != null && !typeImportFilter.isBlank()
                    && !importsOrSamePackage(project, unit, typeImportFilter)) {
                continue;
            }
            final String src = sourceText(project, unit);
            if (src == null) {
                continue;
            }
            final String masked = maskLiteralsAndComments(src);
            final Matcher m = pattern.matcher(masked);
            while (m.find()) {
                final int offset = m.start();
                hits.add(new UsageHit(unit.getSourceFile(), lineOf(src, offset) , offset,
                        src.substring(m.start(), m.end())));
            }
        }
        hits.sort(Comparator.comparing(UsageHit::file).thenComparingInt(UsageHit::offset));
        return hits;
    }

    /**
     * Import filter semantics: the unit imports the type (single-type import whose name equals the
     * filter or ends with "." + simpleName) or the type lives in the unit's own package. Deliberately
     * NOT {@link LiteProject#resolveType(String, LiteCompilationUnit)}: its unique-simple-name
     * fallback would resolve the type in every unit and make the filter a no-op.
     */
    private static boolean importsOrSamePackage(LiteProject project, LiteCompilationUnit unit, String typeName) {
        final String simple = typeName.contains(".") ? typeName.substring(typeName.lastIndexOf('.') + 1) : typeName;
        final String pkg = unit.getPackageName();
        if (pkg != null && !pkg.isBlank() && project.byFqn(pkg + "." + simple) != null) {
            return true;
        }
        for (ImportDecl imp : unit.getImports()) {
            if (imp.isStaticImport()) {
                continue;
            }
            final String n = imp.getName();
            if (n.equals(typeName) || n.endsWith("." + simple)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Raw source of a unit: the retained {@link LiteCompilationUnit#getSourceText()}, or read from
     * disk when the unit only carries its project-relative file and the project knows its source root.
     */
    private static String sourceText(LiteProject project, LiteCompilationUnit unit) {
        final String retained = unit.getSourceText();
        if (retained != null) {
            return retained;
        }
        final String file = unit.getSourceFile();
        final String root = project.getSourceRoot();
        if (file == null || root == null) {
            return null;
        }
        try {
            return Files.readString(Path.of(root, file));
        } catch (IOException | UncheckedIOException e) {
            return null; // unreadable file: no raw-text hits for this unit
        }
    }

    /**
     * Blanks out comments and string/char literals (LITERAL tokens) with spaces, preserving offsets
     * and newlines — so regex matches inside comments/strings never fire and reported line/offset
     * still refer to the original text.
     */
    static String maskLiteralsAndComments(String src) {
        final char[] chars = src.toCharArray();
        final JavaLiteTokenizer.Result result = JavaLiteTokenizer.tokenize(src);
        for (JavaLiteTokenizer.Token t : result.tokens()) {
            if (t.kind() == JavaLiteTokenizer.Kind.LITERAL) {
                blank(chars, t.start(), t.end());
            }
        }
        for (JavaLiteTokenizer.Comment c : result.comments()) {
            blank(chars, c.start(), c.end());
        }
        return new String(chars);
    }

    private static void blank(char[] chars, int from, int to) {
        for (int i = Math.max(0, from); i < Math.min(chars.length, to); i++) {
            if (chars[i] != '\n' && chars[i] != '\r') {
                chars[i] = ' ';
            }
        }
    }

    private static int lineOf(String src, int offset) {
        int line = 1;
        for (int i = 0; i < offset && i < src.length(); i++) {
            if (src.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }
}
