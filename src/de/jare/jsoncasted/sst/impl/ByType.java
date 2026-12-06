/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.impl;

import de.jare.jsoncasted.sst.ComparatorSstNode;
import de.jare.jsoncasted.sst.SstNode;

/**
 * Compares nodes by their {@link SstNode#nodeType()} (OBJECT/ARRAY/STRING/NUMBER/LONG/BOOLEAN), then by raw scalar
 * value so the order inside one type is still deterministic.
 *
 * @author Janusch Rentenatus
 */
public final class ByType implements ComparatorSstNode {

    private final boolean desc;

    private ByType(boolean desc) {
        this.desc = desc;
    }

    /**
     * Ascending by node type.
     *
     * @return the comparator
     */
    public static ByType ascending() {
        return new ByType(false);
    }

    /**
     * By node type.
     *
     * @param desc true for descending
     * @return the comparator
     */
    public static ByType of(boolean desc) {
        return new ByType(desc);
    }

    @Override
    public int compare(SstNode a, SstNode b) {
        final int t = a.nodeType().compareTo(b.nodeType());
        final int cmp = t != 0 ? t : String.valueOf(a.scalarValue()).compareTo(String.valueOf(b.scalarValue()));
        return desc ? -cmp : cmp;
    }

    @Override
    public String key() {
        return desc ? "-type" : "type";
    }
}
