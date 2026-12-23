/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.javaparser.lite.merge.MergeConflict;
import java.util.List;
import java.util.Set;

/**
 * Immutable payload of one {@link MergeAgent#resolveOpenConflicts} call — exactly one target file
 * of a MERGE run (wjj generator-as-model.md §6.4).
 *
 * @author Janusch Rentenatus
 */
public record MergeAgentRequest(
        /** target file path relative to the target root, e.g. {@code de/jare/demo/Calc.java} */
        String relativePath,
        /** sidecar {@code .gen/<file>.base} content; null when absent or unparseable (additive-only fallback) */
        String baseText,
        /** newly generated content (ours) */
        String oursText,
        /** current file with the user edits (theirs) */
        String theirsText,
        /** deterministic phase-1 merge result — KEEP_USER on every conflict; the agent's safe starting point */
        String mergedSoFar,
        /** the conflicts to decide: rule != CRASH_REGION, resolution OPEN */
        List<MergeConflict> openConflicts,
        /** LiteDiagnostics crash map of theirs — pinned verbatim, never agent-decided */
        Set<String> crashPaths,
        /** run context note (additive-only, sidecar state, …) */
        String note) {
}
