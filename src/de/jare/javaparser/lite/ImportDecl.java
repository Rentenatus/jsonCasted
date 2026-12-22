/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

/**
 * {@code import a.b.C;} / {@code import static a.b.C.m;} declaration of a lite compilation unit.
 *
 * @author Janusch Rentenatus
 */
public class ImportDecl {

    private String name;
    private boolean staticImport;
    private int offset;

    public LiteNodeKind kind() {
        return LiteNodeKind.IMPORT_DECL;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isStaticImport() {
        return staticImport;
    }

    public void setStaticImport(boolean staticImport) {
        this.staticImport = staticImport;
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = offset;
    }
}
