/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

/**
 * Whitebox SPI for the phase-2 merge agent (wjj {@code docs/concepts/generator-as-model.md} §6.4 b).
 * When {@code settings.agentMerge = true} and the deterministic three-way merge produced OPEN
 * conflicts (all rules except {@code CRASH_REGION} — crash regions stay pinned to the user version),
 * {@link MergeEngine} calls {@link #resolveOpenConflicts} once per file with base/ours/theirs plus
 * the conflict list. Implementations live in code, never in JSON — the harnes module implements
 * this by running the harness loop {@code "merge"}; tests inject a mock. Register via
 * {@link MergeEngine#setMergeAgent} (analogous to the {@code LlmBackend} injection).
 *
 * @author Janusch Rentenatus
 */
public interface MergeAgent {

    /**
     * @param request relative path, base/ours/theirs texts, the deterministic merged text, the OPEN
     *                conflicts and the crash-region paths of theirs (see {@link MergeAgentRequest})
     * @return the full resolved file content (may be a COMBINE of both sides), or {@code null} to
     *         decline — then the deterministic KEEP_USER result stays. The result is re-parsed before
     *         anything is written: unparseable results are rejected, the generator never leaves
     *         non-compilable code behind. The sidecar is updated to the new ours only after a
     *         successful write.
     * @throws GenException on agent-internal errors — also falls back to the deterministic result
     */
    String resolveOpenConflicts(MergeAgentRequest request) throws GenException;

    /** Cheap availability probe. Default true. */
    default boolean isAvailable() {
        return true;
    }
}
