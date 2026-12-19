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
 * Root document of a generator JSON (generator-as-model.md §1): imports (wood links to other
 * generator documents/bundles), settings and the ordered rules. Edited in wjj like any other
 * model instance; interpreted by the jc generator engine.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorSet {

    private String name;
    private List<String> imports = new ArrayList<>();
    private GeneratorSettings settings;
    private List<GeneratorRule> rules = new ArrayList<>();

    public GeneratorSet() {
        // JSON reflect construction.
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<String> getImports() {
        return imports;
    }

    public void setImports(List<String> imports) {
        this.imports = imports;
    }

    public GeneratorSettings getSettings() {
        return settings;
    }

    public void setSettings(GeneratorSettings settings) {
        this.settings = settings;
    }

    public List<GeneratorRule> getRules() {
        return rules;
    }

    public void setRules(List<GeneratorRule> rules) {
        this.rules = rules;
    }
}
