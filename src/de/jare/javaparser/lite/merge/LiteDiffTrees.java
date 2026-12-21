/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.jsoncasted.diff.DiffReport;
import de.jare.jsoncasted.diff.DifferableNode;
import de.jare.jsoncasted.diff.MergePlan;
import de.jare.jsoncasted.diff.ThreeWayDiffer;
import de.jare.jsoncasted.diff.TreeDiffer;

/**
 * Entry points to run the jc diff machinery on lite parse trees (wjj
 * {@code docs/concepts/generator-as-model.md} §6.2: the diff view over two Java classes — generated target
 * file vs. user-edited file — is the existing wjj tree diff over the {@link LiteDiffNode} projection of the
 * lite trees).
 *
 * @author Janusch Rentenatus
 */
public final class LiteDiffTrees {

    private LiteDiffTrees() {
    }

    /** wraps a compilation unit as a {@link DifferableNode} root. */
    public static DifferableNode wrap(LiteCompilationUnit unit) {
        return LiteDiffNode.wrapUnit(unit);
    }

    /** two-way diff of two units (e.g. base vs. ours, or ours vs. theirs). */
    public static DiffReport diff(LiteCompilationUnit base, LiteCompilationUnit theirs) {
        return TreeDiffer.diff(wrap(base), wrap(theirs));
    }

    /** three-way diff plan of base/ours/theirs (merge view input). */
    public static MergePlan threeWay(LiteCompilationUnit base, LiteCompilationUnit ours, LiteCompilationUnit theirs) {
        return ThreeWayDiffer.analyze(wrap(base), wrap(ours), wrap(theirs));
    }
}
