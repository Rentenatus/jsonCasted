/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import de.jare.jsoncasted.model.JsonTypeVisibility;
import java.util.ArrayList;
import java.util.List;

/**
 * Scope selector of a rule (generator-as-model.md §2): which model elements the outer loop iterates.
 * Default scope TYPE = all own modeled types; the filters are combinable.
 *
 * @author Janusch Rentenatus
 */
public class ScopeSelector {

    /**
     * Scope path of the outer loop, e.g. {@code [REPO, TYPE]}: iterate repo nodes, and per repo
     * only the types hosted in that repo. Empty means {@code [TYPE]} (all own types, the default).
     * MODEL and TYPE must be the last element of the path — they have no children to nest into.
     */
    private List<Scope> scopes = new ArrayList<>();
    private JsonTypeVisibility visibility;
    private Boolean enumOnly;
    private String namePattern;
    private String packagePattern;
    private Boolean rootOnly;

    public ScopeSelector() {
        // JSON reflect construction.
    }

    public List<Scope> getScopes() {
        return scopes;
    }

    public void setScopes(List<Scope> scopes) {
        this.scopes = scopes;
    }

    /** convenience: the first scope of the path (TYPE when empty) — single-scope rules keep working. */
    public Scope getScope() {
        return scopes == null || scopes.isEmpty() ? Scope.TYPE : scopes.get(0);
    }

    /** convenience: replaces the whole path with a single scope. */
    public void setScope(Scope scope) {
        this.scopes = new ArrayList<>(List.of(scope));
    }

    public JsonTypeVisibility getVisibility() {
        return visibility;
    }

    public void setVisibility(JsonTypeVisibility visibility) {
        this.visibility = visibility;
    }

    public Boolean isEnumOnly() {
        return enumOnly;
    }

    public void setEnumOnly(Boolean enumOnly) {
        this.enumOnly = enumOnly;
    }

    public String getNamePattern() {
        return namePattern;
    }

    public void setNamePattern(String namePattern) {
        this.namePattern = namePattern;
    }

    public String getPackagePattern() {
        return packagePattern;
    }

    public void setPackagePattern(String packagePattern) {
        this.packagePattern = packagePattern;
    }

    public Boolean isRootOnly() {
        return rootOnly;
    }

    public void setRootOnly(Boolean rootOnly) {
        this.rootOnly = rootOnly;
    }
}
