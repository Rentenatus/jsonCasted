/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.OverwriteMode;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the file-level phase-1 merge engine (wjj generator-as-model.md §6.2/§6.3): sidecar
 * {@code .gen/<file>.base}, three-way merge per file, additive-only fallback without sidecar, abort
 * policy (unparseable theirs → skip + keep old), atomic write + sidecar update, run report, and the
 * {@link GeneratorEngine#write} guard that MERGE never plain-overwrites a user-editable file.
 *
 * @author Janusch Rentenatus
 */
public class MergeEngineNGTest {

    private static final String REL = "de/jare/demo/Calc.java";

    private static final String BASE = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
            }
            """;

    private static final String OURS = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
                public int premium() {
                    return 2;
                }
            }
            """;

    private static final String THEIRS = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
                // user logic
                public int userCalc() {
                    return 42;
                }
            }
            """;

    private static GenArtifact mergeArtifact(String content) {
        return new GenArtifact(REL, content, OverwriteMode.MERGE);
    }

    private static Path[] dirs(Path tmp) throws Exception {
        final Path root = Files.createDirectories(tmp.resolve("src-gen"));
        final Path sidecar = Files.createDirectories(tmp.resolve(".gen"));
        return new Path[]{root, sidecar};
    }

    private static void write(Path p, String content) throws Exception {
        Files.createDirectories(p.getParent());
        Files.writeString(p, content, StandardCharsets.UTF_8);
    }

    @Test
    public void mergeInsertsGenMembersKeepsUserCodeAndUpdatesSidecar() throws Exception {
        final Path tmp = Files.createTempDirectory("merge1");
        final Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);

        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8);

        assertEquals(report.getFiles().size(), 1);
        final GenRunReport.FileReport f = report.getFiles().get(0);
        assertEquals(f.getStatus(), GenRunReport.Status.OK);
        assertEquals(f.getMode(), OverwriteMode.MERGE);
        assertTrue(f.isSidecarUpdated());
        assertFalse(report.hasErrors());
        final String merged = Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8);
        assertTrue(merged.contains("premium()"), "gen-added member merged in: " + merged);
        assertTrue(merged.contains("userCalc()"), "user member kept: " + merged);
        assertTrue(merged.contains("// user logic"), "user comment kept: " + merged);
        assertEquals(Files.readString(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), StandardCharsets.UTF_8), OURS,
                "sidecar updated to the new ours");
    }

    @Test
    public void withoutSidecarMergeIsAdditiveOnlyAndNeverDeletes() throws Exception {
        final Path tmp = Files.createTempDirectory("merge2");
        final Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS); // user file exists, no sidecar

        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8);

        assertEquals(report.getFiles().get(0).getStatus(), GenRunReport.Status.OK_ADDITIVE);
        final String merged = Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8);
        assertTrue(merged.contains("userCalc()"), "additive-only: user-only member survives: " + merged);
        assertTrue(merged.contains("premium()"), "gen member inserted: " + merged);
    }

    @Test
    public void unparseableTheirsIsSkippedAndOldContentKept() throws Exception {
        final Path tmp = Files.createTempDirectory("merge3");
        final Path[] d = dirs(tmp);
        final String broken = "package de.jare.demo;\npublic class {\n    void x( {\n";
        write(d[0].resolve(REL), broken);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);

        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8);

        assertEquals(report.getFiles().get(0).getStatus(), GenRunReport.Status.ERROR);
        assertTrue(report.hasErrors());
        assertEquals(Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8), broken,
                "abort policy: old content kept, nothing written");
        assertEquals(Files.readString(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), StandardCharsets.UTF_8), BASE,
                "sidecar untouched on abort");
    }

    @Test
    public void newFileIsCreatedPlainlyWithSidecar() throws Exception {
        final Path tmp = Files.createTempDirectory("merge4");
        final Path[] d = dirs(tmp);
        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8);
        assertEquals(report.getFiles().get(0).getStatus(), GenRunReport.Status.CREATED);
        assertEquals(Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8), OURS);
        assertEquals(Files.readString(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), StandardCharsets.UTF_8), OURS);
    }

    @Test
    public void writeWithMergeModeNeverPlainOverwritesUserFile() throws Exception {
        final Path tmp = Files.createTempDirectory("merge5");
        final Path root = Files.createDirectories(tmp.resolve("src-gen"));
        write(root.resolve(REL), THEIRS);
        write(tmp.resolve(MergeEngine.SIDECAR_FOLDER).resolve(REL + MergeEngine.BASE_SUFFIX), BASE);

        final GeneratorEngine engine = new GeneratorEngine();
        final GenRunReport report = engine.write(List.of(mergeArtifact(OURS)), root.toFile(), "UTF-8",
                OverwriteMode.MERGE);

        assertEquals(report.getFiles().get(0).getStatus(), GenRunReport.Status.OK);
        final String out = Files.readString(root.resolve(REL), StandardCharsets.UTF_8);
        assertTrue(out.contains("userCalc()"), "guard: MERGE write merges, never plain-overwrites: " + out);
        assertTrue(out.contains("premium()"));
    }

    @Test
    public void mixedWriteClearsWholesaleButSkipsMergeTargets() throws Exception {
        final Path tmp = Files.createTempDirectory("merge6");
        final Path root = Files.createDirectories(tmp.resolve("src-gen"));
        write(root.resolve("de/jare/demo/Old.java"), "// stale wholesale file");
        write(root.resolve(REL), THEIRS);
        write(tmp.resolve(MergeEngine.SIDECAR_FOLDER).resolve(REL + MergeEngine.BASE_SUFFIX), BASE);

        final GenArtifact wholesale = new GenArtifact("de/jare/demo/A.java",
                "package de.jare.demo;\npublic class A {}\n", OverwriteMode.WHOLESALE);
        final GeneratorEngine engine = new GeneratorEngine();
        final GenRunReport report = engine.write(List.of(wholesale, mergeArtifact(OURS)), root.toFile(), "UTF-8");

        assertFalse(Files.exists(root.resolve("de/jare/demo/Old.java")), "wholesale clear removed the stale file");
        assertTrue(Files.exists(root.resolve("de/jare/demo/A.java")), "wholesale artifact written");
        final String calc = Files.readString(root.resolve(REL), StandardCharsets.UTF_8);
        assertTrue(calc.contains("userCalc()"), "merge target was NOT cleared by the wholesale pass: " + calc);
        assertEquals(report.getFiles().size(), 2);
        assertTrue(report.toJson().contains("\"status\": \"OK\""), "run report renders as JSON: " + report.toJson());
    }

    @Test
    public void runReportRendersAsMarkers() throws Exception {
        final Path tmp = Files.createTempDirectory("merge7");
        final Path[] d = dirs(tmp);
        // conflict: gen removed old(), user changed it
        final String base = "package de.jare.demo;\npublic class Calc {\n    public int old() {\n        return 0;\n    }\n}\n";
        final String ours = "package de.jare.demo;\npublic class Calc {\n}\n";
        final String theirs = "package de.jare.demo;\npublic class Calc {\n    public int old() {\n        return 99;\n    }\n}\n";
        write(d[0].resolve(REL), theirs);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), base);
        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(ours)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8);

        final List<GenRunReport.MarkerEntry> markers = report.toMarkers();
        assertTrue(markers.stream().anyMatch(m -> GenRunReport.GEN_MERGE_CONFLICT.equals(m.code())
                && m.severity() == de.jare.jsoncasted.validation.core.Severity.WARNING
                && m.message().contains("old")), "conflict marker: " + markers);

        // error: unparseable theirs
        final Path tmp2 = Files.createTempDirectory("merge8");
        final Path[] d2 = dirs(tmp2);
        write(d2[0].resolve(REL), "package de.jare.demo;\npublic class {\n    void x( {\n");
        final GenRunReport report2 = MergeEngine.merge(List.of(mergeArtifact(OURS)), d2[0].toFile(), d2[1].toFile(),
                StandardCharsets.UTF_8);
        assertTrue(report2.toMarkers().stream().anyMatch(m -> GenRunReport.GEN_MERGE_ERROR.equals(m.code())
                && m.severity() == de.jare.jsoncasted.validation.core.Severity.ERROR), "error marker: " + report2.toMarkers());

        // engine keeps the last report for param:genReport
        final GeneratorEngine engine = new GeneratorEngine();
        final GenRunReport r = engine.write(List.of(mergeArtifact(OURS)), d2[0].toFile(), "UTF-8",
                OverwriteMode.MERGE);
        assertSame(engine.getLastRunReport(), r);
    }
}
