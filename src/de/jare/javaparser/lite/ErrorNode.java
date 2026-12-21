/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

/**
 * Recovery node of the Java Lite parser (concept §1): a parse error is NOT terminal — it stays in
 * the tree with position, message and the raw text of the defective section, so tools see
 * "structure + error list" instead of "does not load".
 *
 * @author Janusch Rentenatus
 */
public class ErrorNode {

    private int offset;
    private String message;
    private String rawText;

    public ErrorNode() {
        // JSON reflect construction.
    }

    public ErrorNode(int offset, String message, String rawText) {
        this.offset = offset;
        this.message = message;
        this.rawText = rawText;
    }

    public LiteNodeKind kind() {
        return LiteNodeKind.ERROR;
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = offset;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getRawText() {
        return rawText;
    }

    public void setRawText(String rawText) {
        this.rawText = rawText;
    }
}
