/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.dsl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Root object of a comparator registry file: a named list of {@link DslComparatorDef} declarations that a project
 * can share between several sortable fields (sstnode-konzept.md). Parsed with
 * {@link de.jare.jsoncasted.sst.dsl.def.DslDescriptorDefinition}.
 *
 * <p>
 * Used in JSON: {@code {"_class": "...DslComparatorList", "comparators": [{"name": "byAge", "spec": "age"}, ...]}}</p>
 *
 * @author Janusch Rentenatus
 */
public class DslComparatorList {

    private List<DslComparatorDef> comparators = new ArrayList<>();

    /**
     * Returns all declared comparators.
     *
     * @return an unmodifiable list, empty when none are declared.
     */
    public List<DslComparatorDef> getComparators() {
        return Collections.unmodifiableList(comparators);
    }

    /**
     * Sets the declared comparators (used when loading a registry file).
     *
     * @param comparators the declarations, or null to clear.
     */
    public void setComparators(List<DslComparatorDef> comparators) {
        this.comparators = comparators != null ? new ArrayList<>(comparators) : new ArrayList<>();
    }

    /**
     * Adds a declaration and returns this list for chaining.
     *
     * @param def the declaration to add.
     * @return this list.
     */
    public DslComparatorList add(DslComparatorDef def) {
        this.comparators.add(def);
        return this;
    }

    /**
     * Finds a declaration by its reference name.
     *
     * @param name the name, e.g. {@code "byAge"}.
     * @return the declaration, or {@code null} if none is registered under that name.
     */
    public DslComparatorDef find(String name) {
        if (name == null) {
            return null;
        }
        for (DslComparatorDef next : comparators) {
            if (name.equals(next.getName())) {
                return next;
            }
        }
        return null;
    }
}
