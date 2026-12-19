/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import java.util.ArrayList;
import java.util.List;

/**
 * One rule of a generator set (generator-as-model.md §1): iterates the scope's model elements,
 * switches on the artifact kind and runs its ordered generators.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorRule {

    private String kind = TemplateKinds.CLASS;
    private ScopeSelector scope;
    private String fileNamePattern;
    private List<SetDefNode> sets = new ArrayList<>();
    private List<ParamDefNode> params = new ArrayList<>();
    private List<Generator> generators = new ArrayList<>();

    public GeneratorRule() {
        // JSON reflect construction.
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public ScopeSelector getScope() {
        return scope;
    }

    public void setScope(ScopeSelector scope) {
        this.scope = scope;
    }

    public String getFileNamePattern() {
        return fileNamePattern;
    }

    public void setFileNamePattern(String fileNamePattern) {
        this.fileNamePattern = fileNamePattern;
    }

    public List<SetDefNode> getSets() {
        return sets;
    }

    public void setSets(List<SetDefNode> sets) {
        this.sets = sets;
    }

    public List<ParamDefNode> getParams() {
        return params;
    }

    public void setParams(List<ParamDefNode> params) {
        this.params = params;
    }

    public List<Generator> getGenerators() {
        return generators;
    }

    public void setGenerators(List<Generator> generators) {
        this.generators = generators;
    }
}
