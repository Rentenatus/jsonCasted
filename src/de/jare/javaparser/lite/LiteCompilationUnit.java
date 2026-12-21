/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.util.ArrayList;
import java.util.List;

/**
 * Root of the Java Lite parse model: one source file, signature level only
 * (concept: jc docs/concepts/lite-parse-model.md §3). Package/imports plus top-level type
 * declarations; recovery errors of the whole unit collect in {@link #errors}.
 *
 * @author Janusch Rentenatus
 */
public class LiteCompilationUnit {

    private String packageName = "";
    private List<ImportDecl> imports = new ArrayList<>();
    private List<TypeDecl> types = new ArrayList<>();
    private List<ErrorNode> errors = new ArrayList<>();
    private String sourceFile; // path relative to the project source root, null for ad-hoc parses
    private int startOffset;
    private int endOffset;

    public LiteNodeKind kind() {
        return LiteNodeKind.COMPILATION_UNIT;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public List<ImportDecl> getImports() {
        return imports;
    }

    public void setImports(List<ImportDecl> imports) {
        this.imports = imports;
    }

    public List<TypeDecl> getTypes() {
        return types;
    }

    public void setTypes(List<TypeDecl> types) {
        this.types = types;
    }

    public List<ErrorNode> getErrors() {
        return errors;
    }

    public void setErrors(List<ErrorNode> errors) {
        this.errors = errors;
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public void setSourceFile(String sourceFile) {
        this.sourceFile = sourceFile;
    }

    public int getStartOffset() {
        return startOffset;
    }

    public void setStartOffset(int startOffset) {
        this.startOffset = startOffset;
    }

    public int getEndOffset() {
        return endOffset;
    }

    public void setEndOffset(int endOffset) {
        this.endOffset = endOffset;
    }
}
