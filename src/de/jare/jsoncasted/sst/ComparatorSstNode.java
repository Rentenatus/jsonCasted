/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst;

import java.util.Comparator;

/**
 * A comparator over {@link SstNode} with a named sort key (sstnode-konzept.md). Classic implementations live in
 * {@code de.jare.jsoncasted.sst.impl} (ByString, ByNumber, ByScalar, ByName, ByType). The {@link #then} chain
 * provides fallback levels: on equality of the previous level the next comparator decides (2nd, 3rd, ... key).
 *
 * @author Janusch Rentenatus
 */
public interface ComparatorSstNode extends Comparator<SstNode> {

    /**
     * The sort key description, e.g. {@code "age"} or {@code "-name"} (descending) or a chain
     * {@code "age, name"}.
     *
     * @return the key description, never null
     */
    String key();

    /**
     * Chains a fallback comparator: when this comparator reports equality, the fallback decides. Chainable for
     * multi-level sorting (primary, secondary, tertiary key).
     *
     * @param fallback the next level comparator, not null
     * @return the chained comparator
     */
    default ComparatorSstNode then(ComparatorSstNode fallback) {
        final ComparatorSstNode first = this;
        java.util.Objects.requireNonNull(fallback, "fallback");
        return new ComparatorSstNode() {
            @Override
            public int compare(SstNode a, SstNode b) {
                final int c = first.compare(a, b);
                return c != 0 ? c : fallback.compare(a, b);
            }

            @Override
            public String key() {
                return first.key() + ", " + fallback.key();
            }
        };
    }
}
