/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.javaparser.lite.JavaLiteParserService;
import de.jare.javaparser.lite.JavaLitePrinter;
import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.javaparser.lite.merge.LiteDiagnostics;
import de.jare.javaparser.lite.merge.LiteNorm;
import de.jare.javaparser.lite.merge.LiteThreeWayMerger;
import de.jare.javaparser.lite.merge.MergeConflict;
import de.jare.javaparser.lite.merge.MergeResult;
import de.jare.jsoncasted.gen.OverwriteMode;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * File-level phase-1 merge engine (wjj {@code docs/concepts/generator-as-model.md} §6.2/§6.3, jc
 * {@code docs/concepts/generation-levels.md} §4) for {@link OverwriteMode#MERGE} artifacts (M1a:
 * strategies/enums). Per target file a three-way structured merge:
 *
 * <ul>
 *   <li>{@code base} = sidecar {@code .gen/<file>.base} (default: {@code <targetRoot>/../.gen}) —
 *       snapshot of the last generator emission, never inside the code, no {@code @generated} control
 *       markers;</li>
 *   <li>{@code ours} = the new artifact content, {@code theirs} = the current file with user edits;</li>
 *   <li>parse all three with the jc lite parser (member matching by signature, bodies compared
 *       whitespace-insensitively) and merge with {@link LiteThreeWayMerger};</li>
 *   <li>abort policy per file, never a global hard stop: theirs unparseable → skip, keep old, ERROR;
 *       no sidecar but file exists → additive-only fallback; merge result unparseable → abort, keep
 *       old, ERROR with the conflict list — the generator never leaves non-compilable code behind;</li>
 *   <li>write atomically (temp file + move); on success the sidecar is updated to the new ours.</li>
 * </ul>
 *
 * The phase-2 agent is hooked via the whitebox SPI {@link MergeAgent}: when a run passes
 * {@code agentMerge = true} (from {@code settings.agentMerge}) and an agent is available, all
 * conflicts except CRASH_REGION are marked OPEN and handed to the agent per file; a parseable
 * agent result is written as {@link GenRunReport.Status#OK_AGENT}, anything else falls back to
 * the deterministic KEEP_USER result - the never-leave-uncompilable-code guarantee stays.
 *
 * @author Janusch Rentenatus
 */
public final class MergeEngine {

    /** Sidecar folder name, next to the target root (concept §6.5: sidecars live in {@code .gen/}). */
    public static final String SIDECAR_FOLDER = ".gen";
    /** Sidecar suffix appended to the target file's relative path. */
    public static final String BASE_SUFFIX = ".base";

    /** Registered default phase-2 agent (whitebox, analogous to the LlmBackend injection); null = none. */
    private static volatile MergeAgent defaultAgent;

    /** Registers the default {@link MergeAgent} used by runs with {@code agentMerge = true} (whitebox). */
    public static void setMergeAgent(MergeAgent agent) {
        defaultAgent = agent;
    }

    /** The registered default {@link MergeAgent}, null when none. */
    public static MergeAgent getMergeAgent() {
        return defaultAgent;
    }

    private MergeEngine() {
    }

    /** Default sidecar dir: {@code <targetRoot>/../.gen} (sibling of e.g. {@code src-gen/}). */
    public static File defaultSidecarDir(File targetRoot) {
        return targetRoot.toPath().resolveSibling(SIDECAR_FOLDER).toFile();
    }

    /**
     * Merges the given MERGE-mode artifacts into {@code targetRoot} and returns the run report.
     */
    public static GenRunReport merge(List<GenArtifact> artifacts, File targetRoot, File sidecarDir, Charset charset)
            throws IOException {
        return merge(artifacts, targetRoot, sidecarDir, charset, false, null);
    }

    /**
     * Merges the given MERGE-mode artifacts into {@code targetRoot} and returns the run report.
     * Phase-2 agent: when {@code agentMerge} is set and {@code agent} (or the registered default)
     * is available, every conflict with rule != CRASH_REGION is marked
     * {@link MergeConflict.Resolution#OPEN} and handed to the agent as a {@link MergeAgentRequest};
     * a parseable agent result is written with status {@link GenRunReport.Status#OK_AGENT}, anything
     * else (null, exception, unparseable) falls back to the deterministic KEEP_USER result.
     */
    public static GenRunReport merge(List<GenArtifact> artifacts, File targetRoot, File sidecarDir, Charset charset,
            boolean agentMerge, MergeAgent agent) throws IOException {
        final GenRunReport report = new GenRunReport();
        if (artifacts == null || artifacts.isEmpty()) {
            return report;
        }
        final MergeAgent effective = agent != null ? agent : defaultAgent;
        final boolean useAgent = agentMerge && effective != null;
        final Path root = targetRoot.toPath().normalize();
        final Path sidecarRoot = sidecarDir.toPath().normalize();
        // deterministic order
        final List<GenArtifact> sorted = new ArrayList<>(artifacts);
        sorted.sort(Comparator.comparing(GenArtifact::getRelativePath));
        for (GenArtifact artifact : sorted) {
            mergeOne(artifact, root, sidecarRoot, charset, report, useAgent, effective);
        }
        return report;
    }

    private static void mergeOne(GenArtifact artifact, Path root, Path sidecarRoot, Charset charset,
            GenRunReport report, boolean agentMerge, MergeAgent agent) throws IOException {
        final String rel = artifact.getRelativePath();
        final Path out = root.resolve(rel).normalize();
        if (!out.startsWith(root)) {
            throw new GenException("artifact path escapes target root: " + rel);
        }
        final Path base = sidecarRoot.resolve(rel + BASE_SUFFIX).normalize();
        if (!base.startsWith(sidecarRoot)) {
            throw new GenException("sidecar path escapes sidecar dir: " + rel);
        }
        final OverwriteMode mode = artifact.getMode() == null ? OverwriteMode.MERGE : artifact.getMode();

        if (!Files.isRegularFile(out)) {
            // new file: plain write + sidecar
            writeAtomically(out, artifact.getContent(), charset);
            writeAtomically(base, artifact.getContent(), charset);
            report.add(new GenRunReport.FileReport(rel, mode, GenRunReport.Status.CREATED, List.of(), true, ""));
            return;
        }

        final String theirsText = Files.readString(out, charset);
        final LiteCompilationUnit theirs = JavaLiteParserService.parse(theirsText);
        if (LiteDiagnostics.hasUnitErrors(theirs)) {
            // unit-level recovery errors cannot be localized to a member -> whole file stays untouched
            report.add(new GenRunReport.FileReport(rel, mode, GenRunReport.Status.ERROR, List.of(), false,
                    "theirs has unit-level parse errors (" + errorCount(theirs) + " error nodes) — skipped, old content kept"));
            return;
        }
        // type/member-level errors of theirs are NOT a file skip: LiteThreeWayMerger pins the crash
        // regions verbatim to the user version (MergeConflict.Rule.CRASH_REGION) and merges the rest
        final LiteCompilationUnit ours = JavaLiteParserService.parse(artifact.getContent());
        if (LiteNorm.hasErrors(ours)) {
            report.add(new GenRunReport.FileReport(rel, mode, GenRunReport.Status.ERROR, List.of(), false,
                    "generated content unparseable (" + errorCount(ours) + " error nodes) — skipped, old content kept"));
            return;
        }
        LiteCompilationUnit baseUnit = null;
        String baseText = null;
        String note = "";
        if (Files.isRegularFile(base)) {
            baseText = Files.readString(base, charset);
            baseUnit = JavaLiteParserService.parse(baseText);
            if (LiteNorm.hasErrors(baseUnit)) {
                note = "sidecar unparseable — additive-only fallback";
                baseUnit = null;
                baseText = null;
            }
        } else {
            note = "no sidecar — additive-only fallback";
        }

        final MergeResult result = LiteThreeWayMerger.merge(baseUnit, ours, theirs);
        final String mergedText = JavaLitePrinter.print(result.getMerged());
        final LiteCompilationUnit check = JavaLiteParserService.parse(mergedText);
        final List<String> conflictStrings = new ArrayList<>();
        for (MergeConflict c : result.getConflicts()) {
            conflictStrings.add(c.toString());
        }
        if (LiteDiagnostics.hasUnitErrors(check)) {
            report.add(new GenRunReport.FileReport(rel, mode, GenRunReport.Status.ERROR, conflictStrings, false,
                    "merge result has unit-level parse errors — aborted, old content kept"));
            return;
        }
        // type-level errors may survive in the merged file: they are the user's own crash regions,
        // pinned verbatim and reported as CRASH_REGION conflicts
        // phase-2 agent: mark all non-crash conflicts OPEN and let the agent resolve them;
        // the deterministic mergedText stays the fallback and was verified parseable above
        final List<MergeConflict> openConflicts;
        if (agentMerge) {
            openConflicts = new ArrayList<>();
            for (MergeConflict c : result.getConflicts()) {
                if (c.getRule() != MergeConflict.Rule.CRASH_REGION) {
                    openConflicts.add(c.asOpen());
                }
            }
        } else {
            openConflicts = List.of();
        }
        String finalText = mergedText;
        GenRunReport.Status status = result.isAdditiveOnly()
                ? GenRunReport.Status.OK_ADDITIVE : GenRunReport.Status.OK;
        if (!openConflicts.isEmpty() && agent != null && agent.isAvailable()) {
            try {
                final String agentText = agent.resolveOpenConflicts(new MergeAgentRequest(rel, baseText,
                        artifact.getContent(), theirsText, mergedText, openConflicts,
                        LiteDiagnostics.crashPaths(theirs), note));
                if (agentText == null || agentText.isBlank()) {
                    note = (note.isEmpty() ? "" : note + "; ")
                            + "merge agent declined - deterministic result kept";
                } else {
                    final LiteCompilationUnit agentCheck = JavaLiteParserService.parse(agentText);
                    if (LiteDiagnostics.hasUnitErrors(agentCheck)) {
                        note = (note.isEmpty() ? "" : note + "; ")
                                + "merge agent result unparseable - deterministic result kept";
                    } else {
                        finalText = agentText;
                        status = GenRunReport.Status.OK_AGENT;
                        note = (note.isEmpty() ? "" : note + "; ")
                                + "OPEN conflicts resolved by merge agent (" + openConflicts.size() + ")";
                    }
                }
            } catch (GenException e) {
                note = (note.isEmpty() ? "" : note + "; ")
                        + "merge agent failed: " + e.getMessage() + " - deterministic result kept";
            }
        }
        writeAtomically(out, finalText, charset);
        writeAtomically(base, artifact.getContent(), charset);
        report.add(new GenRunReport.FileReport(rel, mode, status, conflictStrings, true, note));
    }

    private static int errorCount(LiteCompilationUnit unit) {
        int n = unit.getErrors() == null ? 0 : unit.getErrors().size();
        if (unit.getTypes() != null) {
            for (var t : unit.getTypes()) {
                n += countTypeErrors(t);
            }
        }
        return n;
    }

    private static int countTypeErrors(de.jare.javaparser.lite.TypeDecl t) {
        int n = t.getErrors() == null ? 0 : t.getErrors().size();
        if (t.getNestedTypes() != null) {
            for (var c : t.getNestedTypes()) {
                n += countTypeErrors(c);
            }
        }
        return n;
    }

    /** atomic write: temp file in the same directory + move (cf. harness AtomicFileWrite). */
    static void writeAtomically(Path target, String content, Charset charset) throws IOException {
        Files.createDirectories(target.getParent());
        final Path tmp = Files.createTempFile(target.getParent(), target.getFileName().toString(), ".tmp");
        try {
            Files.writeString(tmp, content, charset);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
