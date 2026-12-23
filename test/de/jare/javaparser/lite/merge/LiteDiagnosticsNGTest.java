/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.JavaLiteParserService;
import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.gen.engine.GenArtifact;
import de.jare.jsoncasted.gen.engine.GenRunReport;
import de.jare.jsoncasted.gen.engine.MergeEngine;
import org.testng.annotations.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * Crash regions / ErrorNode awareness of the lite merge (wjj generator-as-model.md §6.2,
 * branch feature/merge-phase2-errornodes): {@link LiteDiagnostics} answers which nodes of a java
 * file crash and which don't; the {@link LiteThreeWayMerger} pins crash regions verbatim to the
 * user version (MergeConflict.Rule.CRASH_REGION) while clean members/types of the same file still
 * merge; {@link MergeEngine} only skips a file on UNIT-level (unlocalizable) errors.
 *
 * <p>Note on the parser reality: a member-level parse failure currently swallows the failing member
 * into a TYPE-level error (the type's tail), so the pin granularity is the type — clean types in
 * the same file are unaffected.
 */
public class LiteDiagnosticsNGTest {

    private static final String REL = "de/jare/demo/Calc.java";

    /** user file: Calc is clean, Broken has an unbalanced paren -> type-level recovery ErrorNode on Broken. */
    private static final String THEIRS_BROKEN = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
            }
            class Broken {
                public int broken( {
                    return 5;
                }
            }
            """;

    private static final String BASE = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
                public int premium() {
                    return 2;
                }
            }
            class Broken {
                public int broken() {
                    return 5;
                }
            }
            """;

    /** gen changed Calc.basis() to 100 and removed premium(). */
    private static final String OURS = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 100;
                }
            }
            class Broken {
                public int broken() {
                    return 5;
                }
            }
            """;

    @Test
    public void diagnosticsAttributeErrorToTheCrashingTypeOnly() {
        final LiteCompilationUnit unit = JavaLiteParserService.parse(THEIRS_BROKEN);
        final List<LiteDiagnostics.NodeDiagnostic> diags = LiteDiagnostics.of(unit);
        assertFalse(diags.isEmpty(), "the unbalanced paren must produce a recovery error");
        assertTrue(diags.stream().anyMatch(d -> d.typeKey().contains("Broken")),
                "error attributed to the Broken type: " + diags);
        assertTrue(diags.stream().noneMatch(d -> d.typeKey().contains("Calc")),
                "Calc does not crash: " + diags);
        final Set<String> crash = LiteDiagnostics.crashPaths(unit);
        assertTrue(crash.stream().anyMatch(p -> p.contains("Broken")), "crash path contains the type: " + crash);
        assertFalse(crash.contains(""), "no unit-level error here");
        assertFalse(LiteDiagnostics.hasUnitErrors(unit));
    }

    @Test
    public void mergerPinsCrashTypeVerbatimAndMergesTheCleanType() {
        final LiteCompilationUnit base = JavaLiteParserService.parse(BASE);
        final LiteCompilationUnit ours = JavaLiteParserService.parse(OURS);
        final LiteCompilationUnit theirs = JavaLiteParserService.parse(THEIRS_BROKEN);

        final MergeResult result = LiteThreeWayMerger.merge(base, ours, theirs);
        final String merged = de.jare.javaparser.lite.JavaLitePrinter.print(result.getMerged());

        assertTrue(result.getConflicts().stream().anyMatch(c -> c.getRule() == MergeConflict.Rule.CRASH_REGION
                        && c.getMemberKey().contains("Broken")),
                "CRASH_REGION conflict reported on the broken type: " + result.getConflicts());
        assertTrue(merged.contains("return 100;"), "clean type Calc takes the gen change: " + merged);
        assertFalse(merged.contains("premium()"), "gen-removed, user-untouched member really deleted: " + merged);
        assertTrue(merged.contains("broken( {"), "crash type kept verbatim from user: " + merged);
    }

    @Test
    public void mergeEngineMergesFileWithTypeLevelErrorsInsteadOfSkipping() throws Exception {
        final Path tmp = Files.createTempDirectory("merge-crash");
        final Path root = Files.createDirectories(tmp.resolve("src-gen"));
        final Path sidecar = Files.createDirectories(tmp.resolve(".gen"));
        Files.createDirectories(root.resolve(REL).getParent());
        Files.writeString(root.resolve(REL), THEIRS_BROKEN, StandardCharsets.UTF_8);
        Files.createDirectories(sidecar.resolve(REL + MergeEngine.BASE_SUFFIX).getParent());
        Files.writeString(sidecar.resolve(REL + MergeEngine.BASE_SUFFIX), BASE, StandardCharsets.UTF_8);

        final GenRunReport report = MergeEngine.merge(
                List.of(new GenArtifact(REL, OURS, OverwriteMode.MERGE)),
                root.toFile(), sidecar.toFile(), StandardCharsets.UTF_8);

        assertEquals(report.getFiles().size(), 1);
        final GenRunReport.FileReport f = report.getFiles().get(0);
        assertEquals(f.getStatus(), GenRunReport.Status.OK,
                "type-level errors no longer skip the file: " + report.getFiles());
        assertTrue(f.getConflicts().stream().anyMatch(s -> s.contains("CRASH_REGION")),
                "crash region reported: " + f.getConflicts());
        final String merged = Files.readString(root.resolve(REL), StandardCharsets.UTF_8);
        assertTrue(merged.contains("return 100;"), "gen change merged into the clean type: " + merged);
        assertTrue(merged.contains("broken( {"), "user's crash type pinned verbatim: " + merged);
    }

    @Test
    public void mergeEngineStillSkipsFileOnUnitLevelErrors() throws Exception {
        final Path tmp = Files.createTempDirectory("merge-crash2");
        final Path root = Files.createDirectories(tmp.resolve("src-gen"));
        final Path sidecar = Files.createDirectories(tmp.resolve(".gen"));
        // unit-level garbage: unbalanced braces at file level
        Files.createDirectories(root.resolve(REL).getParent());
        Files.writeString(root.resolve(REL), "package de.jare.demo;\npublic class {{{\n", StandardCharsets.UTF_8);
        Files.createDirectories(sidecar.resolve(REL + MergeEngine.BASE_SUFFIX).getParent());
        Files.writeString(sidecar.resolve(REL + MergeEngine.BASE_SUFFIX), BASE, StandardCharsets.UTF_8);

        final GenRunReport report = MergeEngine.merge(
                List.of(new GenArtifact(REL, OURS, OverwriteMode.MERGE)),
                root.toFile(), sidecar.toFile(), StandardCharsets.UTF_8);

        final GenRunReport.FileReport f = report.getFiles().get(0);
        assertEquals(f.getStatus(), GenRunReport.Status.ERROR, "unit-level errors still skip the file");
        assertTrue(Files.readString(root.resolve(REL), StandardCharsets.UTF_8).contains("{{{"),
                "old content kept untouched");
    }
}
