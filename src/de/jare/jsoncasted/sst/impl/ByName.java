/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.impl;

import de.jare.jsoncasted.sst.ComparatorSstNode;
import de.jare.jsoncasted.sst.SstNode;

/**
 * Compares nodes by their {@link SstNode#name()} (member key / property name), nulls last.
 *
 * @author Janusch Rentenatus
 */
public final class ByName implements ComparatorSstNode {

    private final boolean desc;

    private ByName(boolean desc) {
        this.desc = desc;
    }

    /**
     * Ascending by name.
     *
     * @return the comparator
     */
    public static ByName ascending() {
        return new ByName(false);
    }

    /**
     * By name.
     *
     * @param desc true for descending
     * @return the comparator
     */
    public static ByName of(boolean desc) {
        return new ByName(desc);
    }

    @Override
    public int compare(SstNode a, SstNode b) {
        final String n1 = a != null ? a.name() : null;
        final String n2 = b != null ? b.name() : null;
        final int cmp;
        if (n1 == null && n2 == null) {
            cmp = 0;
        } else if (n1 == null) {
            cmp = 1;
        } else if (n2 == null) {
            cmp = -1;
        } else {
            cmp = n1.compareTo(n2);
        }
        return desc ? -cmp : cmp;
    }

    @Override
    public String key() {
        return desc ? "-name" : "name";
    }
}
