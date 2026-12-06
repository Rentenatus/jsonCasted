/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.dsl;

import de.jare.jsoncasted.sst.ComparatorSstNode;
import de.jare.jsoncasted.sst.impl.DslComparator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Serializable declaration of a named comparator (sstnode-konzept.md): the model declares it as plain data, the
 * editor resolves it by name and only on use parses the spec.
 *
 * <p>
 * The {@code spec} string is stored verbatim and is NOT parsed here - {@link #toComparator()} substitutes the
 * {@code ${0}}, {@code ${1}}, ... placeholders with {@link #getParams()} and then calls
 * {@link DslComparator#parse(String)}, which validates the grammar. No comparator classes are loaded at runtime -
 * jc interprets the spec itself.</p>
 *
 * <p>
 * Used in JSON (description files, comparator registry files):
 * {@code {"_class": "...DslComparatorDef", "name": "byAge", "spec": "age", "params": ["..."]}}</p>
 *
 * @author Janusch Rentenatus
 */
public class DslComparatorDef {

    private String name;
    private String spec;
    private List<String> params = new ArrayList<>();

    /**
     * No-arg constructor for the reflective parse.
     */
    public DslComparatorDef() {
    }

    /**
     * Constructs a comparator declaration.
     *
     * @param name the reference name used by the {@code @sortableList:<field>} whitelist (must not be null).
     * @param spec the DSL spec, stored verbatim (must not be null).
     */
    public DslComparatorDef(String name, String spec) {
        setName(name);
        setSpec(spec);
    }

    /**
     * Returns the reference name of this declaration.
     *
     * @return the name, e.g. {@code "byAge"}
     */
    public String getName() {
        return name;
    }

    /**
     * Sets the reference name.
     *
     * @param name the name, e.g. {@code "byAge"}.
     */
    public void setName(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    /**
     * Returns the DSL spec, unparsed.
     *
     * @return the spec, e.g. {@code "age, -lower(name)"}
     */
    public String getSpec() {
        return spec;
    }

    /**
     * Sets the DSL spec, stored verbatim (not parsed here).
     *
     * @param spec the spec.
     */
    public void setSpec(String spec) {
        this.spec = Objects.requireNonNull(spec, "spec");
    }

    /**
     * Returns the substitution parameters for the {@code ${i}} placeholders of the spec.
     *
     * @return an unmodifiable list, empty when no params are declared.
     */
    public List<String> getParams() {
        return Collections.unmodifiableList(params);
    }

    /**
     * Sets the substitution parameters (used when loading a declaration file).
     *
     * @param params the params, or null to clear.
     */
    public void setParams(List<String> params) {
        this.params = params != null ? new ArrayList<>(params) : new ArrayList<>();
    }

    /**
     * Adds a substitution param and returns this declaration for chaining.
     *
     * @param param the param value for the next free {@code ${i}} placeholder.
     * @return this declaration.
     */
    public DslComparatorDef withParam(String param) {
        this.params.add(param);
        return this;
    }

    /**
     * Builds the comparator: substitutes the {@code ${i}} placeholders of the spec with the params and parses the
     * result via {@link DslComparator#parse(String)}.
     *
     * @return the comparator, never null.
     * @throws IllegalArgumentException on malformed spec (from {@link DslComparator#parse(String)}).
     */
    public ComparatorSstNode toComparator() {
        String resolved = spec;
        for (int i = 0; i < params.size(); i++) {
            resolved = resolved.replace("${" + i + "}", params.get(i));
        }
        return DslComparator.parse(resolved);
    }

    @Override
    public String toString() {
        return "DslComparatorDef[name=" + name + ", spec=" + spec + ", params=" + params + "]";
    }
}
