/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Portable corpus guard over the COMMITTED mirror fixtures in {@code assets/lite_mirrors}
 * (test_assets is the surefire working directory; fallback for repo-root CWD). Each mirror file is a
 * minimal reproduction of a real-world error pattern found in the external corpora (oagg, supply) or
 * the whitebox review — the external repos themselves are NOT referenced, so this test runs
 * identically on every machine. All mirror files must parse with their expected recovery-error count
 * (only ReviewStrayClosers carries errors, by design) and every cleanly parsed unit must roundtrip
 * through print → reparse → print identically.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteMirrorCorpusNGTest {

    /** Mirror file → expected recovery error count (unit + all type levels). */
    private static final Map<String, Integer> EXPECTED_ERRORS = Map.of(
            "OaggCStyleArrayDeclarators.java", 0,
            "OaggGenericCtorArgsInMultiDecl.java", 0,
            "OaggCommentInsideArrayInitializer.java", 0,
            "SupplyEmptyMemberDeclarations.java", 0,
            "SupplyEnumConstantWithCommentArgs.java", 0,
            "SupplyAnonClassWithCommentArgs.java", 0,
            "ReviewStrayClosers.java", 2,
            "TrailingCommentOnMember.java", 0,
            "AnnotationTypeWithDefault.java", 0);

    private static Path mirrorDir() {
        for (String base : new String[]{".", "test_assets"}) {
            final Path d = Path.of(base, "assets", "lite_mirrors");
            if (Files.isDirectory(d)) {
                return d;
            }
        }
        fail("committed mirror dir assets/lite_mirrors not found (CWD=" + Path.of(".").toAbsolutePath() + ")");
        return null;
    }

    private static LiteProject loadMirrors() throws IOException {
        return JavaLiteProjectService.loadProject(mirrorDir(), "mirrors");
    }

    private static int unitErrorCount(LiteCompilationUnit u) {
        int n = u.getErrors().size();
        for (TypeDecl t : allTypes(u)) {
            n += t.getErrors().size();
        }
        return n;
    }

    private static List<TypeDecl> allTypes(LiteCompilationUnit u) {
        final List<TypeDecl> out = new ArrayList<>(u.getTypes());
        for (TypeDecl t : new ArrayList<>(u.getTypes())) {
            collectNested(t, out);
        }
        return out;
    }

    private static void collectNested(TypeDecl t, List<TypeDecl> out) {
        for (FieldDecl f : t.getFields()) {
            if (f.getAnonymousClass() != null) {
                out.add(f.getAnonymousClass());
                collectNested(f.getAnonymousClass(), out);
            }
        }
        for (TypeDecl n : t.getNestedTypes()) {
            if (!out.contains(n)) {
                out.add(n);
                collectNested(n, out);
            }
        }
    }

    @Test
    public void mirrorFixturesParseWithExpectedErrorCounts() throws Exception {
        final LiteProject p = loadMirrors();
        final long files = Files.walk(mirrorDir()).filter(f -> f.toString().endsWith(".java")).count();
        assertEquals(p.getUnits().size(), (int) files, "every mirror file became a unit");
        assertEquals(p.getUnits().size(), EXPECTED_ERRORS.size(), "all expected mirror files present");
        for (LiteCompilationUnit u : p.getUnits()) {
            final String name = Path.of(u.getSourceFile()).getFileName().toString();
            final int expected = EXPECTED_ERRORS.getOrDefault(name, -1);
            assertTrue(expected >= 0, "unexpected mirror file: " + name);
            assertEquals(unitErrorCount(u), expected, "recovery errors of " + name);
        }
    }

    @Test
    public void mirrorFindingsAreStructurallyHandled() throws Exception {
        final LiteProject p = loadMirrors();

        // oagg: C-style array declarators normalize to Java-style array types (fields AND params)
        final TypeDecl cStyle = p.byFqn("mirrors.OaggCStyleArrayDeclarators");
        assertNotNull(cStyle);
        assertEquals(cStyle.getFields().get(0).getType(), "int[]");
        assertEquals(cStyle.getFields().get(1).getType(), "String[]");
        assertEquals(cStyle.getMethods().get(0).getParams().get(0).getType(), "int[]");
        final MethodDecl getMethod = cStyle.getMethods().stream().filter(m -> m.getName().equals("getMethod")).findFirst().orElseThrow();
        assertEquals(getMethod.getParams().get(2).getType(), "Class<?>[]");

        // oagg: ',' inside generic ctor args does not split multi-declarations; '>>' fine; '<' comparison splits
        final TypeDecl multi = p.byFqn("mirrors.OaggGenericCtorArgsInMultiDecl");
        assertNotNull(multi);
        assertEquals(multi.getFields().stream().map(FieldDecl::getName).toList(),
                List.of("m", "n", "deep", "x", "y"));
        assertEquals(multi.getFields().get(0).getInitializerRaw(), "new HashMap<String, Integer>()");
        assertEquals(multi.getFields().get(2).getType(), "Map<String, HashSet<Object>>");
        assertEquals(multi.getFields().get(3).getInitializerRaw(), "1 < 2");

        // oagg: comments inside the array initializer stay in the raw initializer only
        final TypeDecl comments = p.byFqn("mirrors.OaggCommentInsideArrayInitializer");
        assertNotNull(comments);
        final FieldDecl nameList = comments.getFields().get(0);
        assertEquals(nameList.getType(), "String[]");
        assertTrue(nameList.getInitializerRaw().contains("// first comment"));
        assertEquals(comments.getMethods().get(0).getLeadingComments().size(), 1,
                "only the javadoc attaches to m: " + comments.getMethods().get(0).getLeadingComments());

        // supply: empty member declarations skipped, both members parsed
        final LiteCompilationUnit empty = p.byFile("SupplyEmptyMemberDeclarations.java");
        assertEquals(empty.getTypes().size(), 2, "class + second top-level class after stray ';'");
        assertEquals(empty.getTypes().get(0).getMethods().stream().map(MethodDecl::getName).toList(),
                List.of("initDefault", "other"));

        // supply: enum constants with comment args + class bodies stay structured
        final TypeDecl en = p.byFqn("mirrors.SupplyEnumConstantWithCommentArgs");
        assertNotNull(en);
        assertEquals(en.getKind(), TypeKind.ENUM);
        assertEquals(en.getFields().size(), 2, "X and Z as constant fields");
        assertNotNull(en.getFields().get(1).getAnonymousClass(), "Z has a constant body");
        assertEquals(en.getFields().get(1).getInitializerRaw(), "(/* deep */)");

        // supply: anon class with comment args — comment in headerParamsRaw, not on first member
        final TypeDecl anonHost = p.byFqn("mirrors.SupplyAnonClassWithCommentArgs");
        final TypeDecl anon = anonHost.getFields().get(0).getAnonymousClass();
        assertNotNull(anon);
        assertEquals(anon.getHeaderParamsRaw(), "/* why */");
        assertTrue(anon.getMethods().get(0).getLeadingComments().isEmpty());

        // review: stray closers — following members survive, anon stays structured with 1 error
        final TypeDecl rev = p.byFqn("mirrors.ReviewStrayClosers");
        assertNotNull(rev);
        assertEquals(rev.getFields().stream().map(FieldDecl::getName).toList(), List.of("brokenInit", "good", "r"));
        assertEquals(rev.getFields().get(0).getInitializerRaw(), "f(1))");
        assertEquals(rev.getMethods().stream().map(MethodDecl::getName).toList(), List.of("n"));
        final TypeDecl revAnon = rev.getFields().get(2).getAnonymousClass();
        assertNotNull(revAnon);
        assertEquals(revAnon.getMethods().stream().map(MethodDecl::getName).toList(), List.of("run"));
        assertEquals(revAnon.getFields().stream().map(FieldDecl::getName).toList(), List.of("good2"));
        assertEquals(revAnon.getErrors().size(), 1);
    }

    @Test
    public void cleanMirrorUnitsRoundtripThroughPrintAndReparse() throws Exception {
        final LiteProject p = loadMirrors();
        int clean = 0;
        final List<String> nonIdempotent = new ArrayList<>();
        for (LiteCompilationUnit u : p.getUnits()) {
            if (unitErrorCount(u) != 0) {
                continue; // error units are not print-idempotent by design (see lite-parse-model.md §9)
            }
            clean++;
            final String p1 = JavaLitePrinter.print(u);
            final String p2 = JavaLitePrinter.print(JavaLiteParserService.parse(p1));
            if (!p1.equals(p2)) {
                nonIdempotent.add(u.getSourceFile());
            }
        }
        System.out.println("[mirrors] units=" + p.getUnits().size() + " cleanUnits=" + clean
                + " nonIdempotent=" + nonIdempotent.size());
        assertEquals(clean, EXPECTED_ERRORS.size() - 1, "all but the intentional-error mirror are clean");
        assertTrue(nonIdempotent.isEmpty(), "printer idempotent on every clean mirror unit: " + nonIdempotent);
    }
}
