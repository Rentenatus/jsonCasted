/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.validation.core.Severity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Run report of one generator write (wjj {@code docs/concepts/generator-as-model.md} §6.3): one entry
 * per target file with status, mode, conflicts and sidecar update. Rendered as JSON (also consumable
 * as internal document {@code param:genReport}) and as wjj validation markers on the generator node.
 *
 * @author Janusch Rentenatus
 */
public class GenRunReport {

    /** marker codes for the wjj rendering of a run report (validation-markers.md pattern). */
    public static final String GEN_MERGE_ERROR = "gen.merge.error";
    public static final String GEN_MERGE_CONFLICT = "gen.merge.conflict";
    public static final String GEN_MERGE_ADDITIVE = "gen.merge.additive";
    public static final String GEN_MERGE_AGENT = "gen.merge.agent";

    /** one marker row: where (file path) + what (severity/code/message). */
    public record MarkerEntry(String path, Severity severity, String code, String message) {
    }

    public enum Status {
        /** written (wholesale or merged) */
        OK,
        /** merged additive-only: no sidecar existed, nothing was deleted/overwritten */
        OK_ADDITIVE,
        /** merged; the OPEN conflicts were resolved by the phase-2 merge agent (agentMerge=true) */
        OK_AGENT,
        /** new file created (no previous target file) */
        CREATED,
        /** file skipped, old content kept (unparseable theirs/ours or unparseable merge result) */
        ERROR
    }

    /** one target file of the run. */
    public static class FileReport {

        private final String relativePath;
        private final OverwriteMode mode;
        private final Status status;
        private final List<String> conflicts;
        private final boolean sidecarUpdated;
        private final String note;

        public FileReport(String relativePath, OverwriteMode mode, Status status, List<String> conflicts,
                boolean sidecarUpdated, String note) {
            this.relativePath = relativePath;
            this.mode = mode;
            this.status = status;
            this.conflicts = conflicts == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(conflicts));
            this.sidecarUpdated = sidecarUpdated;
            this.note = note == null ? "" : note;
        }

        public String getRelativePath() {
            return relativePath;
        }

        public OverwriteMode getMode() {
            return mode;
        }

        public Status getStatus() {
            return status;
        }

        public List<String> getConflicts() {
            return conflicts;
        }

        public boolean isSidecarUpdated() {
            return sidecarUpdated;
        }

        public String getNote() {
            return note;
        }
    }

    private final List<FileReport> files = new ArrayList<>();

    public void add(FileReport report) {
        files.add(report);
    }

    public List<FileReport> getFiles() {
        return Collections.unmodifiableList(files);
    }

    public boolean hasErrors() {
        return files.stream().anyMatch(f -> f.getStatus() == Status.ERROR);
    }

    public boolean hasConflicts() {
        return files.stream().anyMatch(f -> !f.getConflicts().isEmpty());
    }

    /**
     * Marker view of the report (wjj generator-as-model.md §6.3: rendered as validation markers on the
     * generator node / gen-partition file): ERROR files → {@link #GEN_MERGE_ERROR}, each conflict →
     * {@link #GEN_MERGE_CONFLICT} (WARNING), additive-only merges → {@link #GEN_MERGE_ADDITIVE} (INFO).
     */
    public List<MarkerEntry> toMarkers() {
        final List<MarkerEntry> out = new ArrayList<>();
        for (FileReport f : files) {
            if (f.getStatus() == Status.ERROR) {
                final String msg = f.getNote().isEmpty() ? "merge aborted, old content kept"
                        : f.getNote();
                out.add(new MarkerEntry(f.getRelativePath(), Severity.ERROR, GEN_MERGE_ERROR, msg));
            }
            for (String c : f.getConflicts()) {
                out.add(new MarkerEntry(f.getRelativePath(), Severity.WARNING, GEN_MERGE_CONFLICT, c));
            }
            if (f.getStatus() == Status.OK_AGENT) {
                out.add(new MarkerEntry(f.getRelativePath(), Severity.INFO, GEN_MERGE_AGENT,
                        "OPEN conflicts resolved by the phase-2 merge agent: " + f.getNote()));
            }
            if (f.getStatus() == Status.OK_ADDITIVE) {
                out.add(new MarkerEntry(f.getRelativePath(), Severity.INFO, GEN_MERGE_ADDITIVE,
                        "additive-only merge (no sidecar): nothing deleted or overwritten"));
            }
        }
        return out;
    }

    /** JSON rendering of the report (§6.3: one JSON per run, also exposed as {@code param:genReport}). */
    public String toJson() {
        final StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"files\": [");
        for (int i = 0; i < files.size(); i++) {
            final FileReport f = files.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("\n    {\"path\": ").append(json(f.relativePath));
            sb.append(", \"mode\": ").append(json(f.mode == null ? null : f.mode.getName()));
            sb.append(", \"status\": ").append(json(f.status.name()));
            sb.append(", \"sidecarUpdated\": ").append(f.sidecarUpdated);
            sb.append(", \"conflicts\": [");
            for (int c = 0; c < f.conflicts.size(); c++) {
                if (c > 0) {
                    sb.append(", ");
                }
                sb.append(json(f.conflicts.get(c)));
            }
            sb.append(']');
            if (!f.note.isEmpty()) {
                sb.append(", \"note\": ").append(json(f.note));
            }
            sb.append('}');
        }
        sb.append("\n  ]\n}");
        return sb.toString();
    }

    private static String json(String s) {
        if (s == null) {
            return "null";
        }
        final StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    @Override
    public String toString() {
        return toJson();
    }
}
