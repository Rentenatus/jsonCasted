/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.LiteCompilationUnit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Result of a {@link LiteThreeWayMerger#merge}: the merged unit plus the conflict list. When
 * {@code additiveOnly} is set, there was no base — only insertions were applied, nothing was removed or
 * overwritten (wjj {@code docs/concepts/generator-as-model.md} §6.3 additive-only fallback).
 *
 * @author Janusch Rentenatus
 */
public final class MergeResult {

    private final LiteCompilationUnit merged;
    private final List<MergeConflict> conflicts;
    private final boolean additiveOnly;

    public MergeResult(LiteCompilationUnit merged, List<MergeConflict> conflicts, boolean additiveOnly) {
        this.merged = merged;
        this.conflicts = conflicts == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(conflicts));
        this.additiveOnly = additiveOnly;
    }

    public LiteCompilationUnit getMerged() {
        return merged;
    }

    public List<MergeConflict> getConflicts() {
        return conflicts;
    }

    public boolean isAdditiveOnly() {
        return additiveOnly;
    }

    public boolean hasConflicts() {
        return !conflicts.isEmpty();
    }
}
