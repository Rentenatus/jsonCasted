/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

/**
 * One member-level difference between two lite parse trees (the diff view input, wjj
 * {@code docs/concepts/generator-as-model.md} §6.2: "if we have the diff, we know whether the generator
 * added something"). Matching is by signature key, never by text position.
 *
 * @author Janusch Rentenatus
 */
public final class MemberDiff {

    public enum ChangeType {
        /** member present in b, absent in a */
        ADDED,
        /** member present in a, absent in b */
        REMOVED,
        /** present in both, normalized signature or body differs */
        MODIFIED
    }

    /** what part changed for MODIFIED entries */
    public enum Part {
        SIGNATURE, BODY, SIGNATURE_AND_BODY, NONE
    }

    private final String memberKey;
    private final ChangeType changeType;
    private final Part part;

    public MemberDiff(String memberKey, ChangeType changeType, Part part) {
        this.memberKey = memberKey;
        this.changeType = changeType;
        this.part = part == null ? Part.NONE : part;
    }

    public String getMemberKey() {
        return memberKey;
    }

    public ChangeType getChangeType() {
        return changeType;
    }

    public Part getPart() {
        return part;
    }

    @Override
    public String toString() {
        return changeType + " " + memberKey + (part != Part.NONE ? " (" + part + ")" : "");
    }
}
