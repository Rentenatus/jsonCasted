/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import java.util.List;

/**
 * Definition of a custom set on a rule (generator-as-model.md §5), e.g.
 * {@code customSet42 = SQL(source=fields, query="WHERE required = true")}. Every set is really a
 * {@code Set<T>} — {@code elementType} declares T (FQN of a described type, or a descriptor class
 * name such as {@code de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor} for the built-in
 * sets like {@code fields}). ForEach loops can iterate custom set names like any collection path.
 *
 * @author Janusch Rentenatus
 */
public class SetDefNode {

    private String name;
    private String elementType;
    private String source;
    private SetOp op = SetOp.SQL;
    private String query;
    private String searchGetter;
    private List<String> dependencies;
    private SortMode sortMode = SortMode.ASC;
    private DepTraversal traversal = DepTraversal.POST;
    private OnCycle onCycle = OnCycle.ERROR;

    public SetDefNode() {
        // JSON reflect construction.
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getElementType() {
        return elementType;
    }

    public void setElementType(String elementType) {
        this.elementType = elementType;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public SetOp getOp() {
        return op;
    }

    public void setOp(SetOp op) {
        this.op = op;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    /** DEPSORT: nested bean path naming each element, e.g. {@code typeName} or {@code meta.typeName}; blank = the element itself is the key. */
    public String getSearchGetter() {
        return searchGetter;
    }

    public void setSearchGetter(String searchGetter) {
        this.searchGetter = searchGetter;
    }

    /** DEPSORT: dependency dot-paths, e.g. {@code fields.typeName} / {@code constructorParams.typeName}; intermediate collections are iterated, entries are additive. */
    public List<String> getDependencies() {
        return dependencies;
    }

    public void setDependencies(List<String> dependencies) {
        this.dependencies = dependencies;
    }

    /** DEPSORT: ASC (default) = independent (depth 0) first, DESC = deepest first. */
    public SortMode getSortMode() {
        return sortMode;
    }

    public void setSortMode(SortMode sortMode) {
        this.sortMode = sortMode;
    }

    /** DEPSORT: POST (default) emits a node after its dependencies, PRE before them. */
    public DepTraversal getTraversal() {
        return traversal;
    }

    public void setTraversal(DepTraversal traversal) {
        this.traversal = traversal;
    }

    /** DEPSORT: ERROR (default) fails on a dependency cycle, IGNORE cuts the closing edge with a warning. */
    public OnCycle getOnCycle() {
        return onCycle;
    }

    public void setOnCycle(OnCycle onCycle) {
        this.onCycle = onCycle;
    }
}
