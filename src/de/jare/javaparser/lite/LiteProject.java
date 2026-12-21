/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A whole source tree held in memory as lite models (concept: jc docs/concepts/lite-parse-model.md):
 * one {@link LiteCompilationUnit} per {@code .java} file plus indexes by file, package, FQN and simple
 * name. Memory stays near source size — signatures are structured, bodies are raw text. Cross-file
 * type references resolve by name via {@link #resolveType(String, LiteCompilationUnit)} (FQN → same
 * package → single-type import → unique simple name), the same order our JSON builder uses.
 *
 * @author Janusch Rentenatus
 */
public class LiteProject {

    private String name;
    private String sourceRoot;
    private final List<String> warnings = new ArrayList<>();
    private final List<LiteCompilationUnit> units = new ArrayList<>();
    private final Map<String, LiteCompilationUnit> byFile = new LinkedHashMap<>();
    private final Map<String, List<TypeDecl>> byPackage = new LinkedHashMap<>();
    private final Map<String, TypeDecl> byFqn = new LinkedHashMap<>();
    private final Map<String, List<TypeDecl>> bySimpleName = new LinkedHashMap<>();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSourceRoot() {
        return sourceRoot;
    }

    public void setSourceRoot(String sourceRoot) {
        this.sourceRoot = sourceRoot;
    }

    public List<LiteCompilationUnit> getUnits() {
        return units;
    }

    /** Non-fatal load notes (unresolvable dependency jars, skipped constructs). */
    public List<String> getWarnings() {
        return warnings;
    }

    public LiteCompilationUnit byFile(String relativePath) {
        return byFile.get(relativePath);
    }

    public List<TypeDecl> byPackage(String packageName) {
        return byPackage.getOrDefault(packageName, List.of());
    }

    public TypeDecl byFqn(String fqn) {
        return byFqn.get(fqn);
    }

    public List<TypeDecl> bySimpleName(String simpleName) {
        return bySimpleName.getOrDefault(simpleName, List.of());
    }

    /** Number of parse-recovery error nodes over all units. */
    public int totalErrors() {
        int n = 0;
        for (LiteCompilationUnit u : units) {
            n += u.getErrors().size();
            for (TypeDecl t : u.getTypes()) {
                n += t.getErrors().size();
            }
        }
        return n;
    }

    /**
     * Resolves a type reference as written in a signature of {@code from} — order: exact FQN,
     * same package, single-type import of the unit, unique simple name in the project. Null when
     * unresolvable or ambiguous.
     */
    public TypeDecl resolveType(String name, LiteCompilationUnit from) {
        if (name == null || name.isBlank()) {
            return null;
        }
        final String simple = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : name;
        if (name.contains(".")) {
            final TypeDecl fqn = byFqn.get(name);
            if (fqn != null) {
                return fqn;
            }
        }
        if (from != null) {
            final TypeDecl samePackage = byFqn.get(from.getPackageName() + "." + simple);
            if (samePackage != null) {
                return samePackage;
            }
            for (ImportDecl imp : from.getImports()) {
                if (!imp.isStaticImport() && imp.getName().endsWith("." + simple)) {
                    final TypeDecl viaImport = byFqn.get(imp.getName());
                    if (viaImport != null) {
                        return viaImport;
                    }
                }
            }
        }
        final List<TypeDecl> candidates = bySimpleName.get(simple);
        return candidates != null && candidates.size() == 1 ? candidates.get(0) : null;
    }

    void addUnit(LiteCompilationUnit unit, String relativePath) {
        unit.setSourceFile(relativePath);
        units.add(unit);
        byFile.put(relativePath, unit);
        for (TypeDecl t : unit.getTypes()) {
            indexType(t, unit.getPackageName());
        }
    }

    private void indexType(TypeDecl t, String pkg) {
        final String fqn = pkg == null || pkg.isBlank() ? t.getName() : pkg + "." + t.getName();
        byFqn.put(fqn, t);
        bySimpleName.computeIfAbsent(t.getName(), k -> new ArrayList<>()).add(t);
        byPackage.computeIfAbsent(pkg == null ? "" : pkg, k -> new ArrayList<>()).add(t);
        for (TypeDecl n : t.getNestedTypes()) {
            indexNested(n, fqn);
        }
    }

    private void indexNested(TypeDecl t, String outerFqn) {
        final String fqn = outerFqn + "." + t.getName();
        byFqn.put(fqn, t);
        bySimpleName.computeIfAbsent(t.getName(), k -> new ArrayList<>()).add(t);
        for (TypeDecl n : t.getNestedTypes()) {
            indexNested(n, fqn);
        }
    }
}
