/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

/**
 * One conflict of a three-way lite merge (wjj {@code docs/concepts/generator-as-model.md} §6.2). Phase 1
 * resolves every conflict as {@link Resolution#KEEP_USER} and reports it; {@link Resolution#OPEN} is
 * reserved for the phase-2 agent ({@code settings.agentMerge = true}).
 *
 * @author Janusch Rentenatus
 */
public final class MergeConflict {

    public enum Rule {
        /** gen changed signature/body, user changed it too */
        BOTH_CHANGED,
        /** gen removed the member, user changed it */
        REMOVED_BY_GEN_USER_CHANGED,
        /** gen changed the member, user deleted it */
        GEN_CHANGED_USER_DELETED,
        /** both sides added a member with the same key but different content */
        BOTH_ADDED,
        /** the user's region has lite-parser recovery errors (ErrorNode) — pinned to the user version verbatim */
        CRASH_REGION
    }

    public enum Resolution {
        KEEP_USER, OPEN
    }

    private final String memberKey;
    private final Rule rule;
    private final Resolution resolution;
    private final String detail;

    public MergeConflict(String memberKey, Rule rule, Resolution resolution, String detail) {
        this.memberKey = memberKey;
        this.rule = rule;
        this.resolution = resolution;
        this.detail = detail == null ? "" : detail;
    }

    public String getMemberKey() {
        return memberKey;
    }

    public Rule getRule() {
        return rule;
    }

    public Resolution getResolution() {
        return resolution;
    }

    public String getDetail() {
        return detail;
    }

    /** Copy with {@link Resolution#OPEN} — set by the MergeEngine when settings.agentMerge marks the conflict for the phase-2 agent. */
    public MergeConflict asOpen() {
        return new MergeConflict(memberKey, rule, Resolution.OPEN, detail);
    }

    @Override
    public String toString() {
        return rule + " " + memberKey + " -> " + resolution + (detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
