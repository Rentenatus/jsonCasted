/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

/**
 * One generated file: relative path below the target root and the full content
 * (generated-header + package + imports + body).
 *
 * @author Janusch Rentenatus
 */
public class GenArtifact {

    private final String relativePath;
    private final String content;

    public GenArtifact(String relativePath, String content) {
        this.relativePath = relativePath;
        this.content = content;
    }

    public String getRelativePath() {
        return relativePath;
    }

    public String getContent() {
        return content;
    }

    @Override
    public String toString() {
        return relativePath + " (" + content.length() + " chars)";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof GenArtifact other)) {
            return false;
        }
        return relativePath.equals(other.relativePath) && content.equals(other.content);
    }

    @Override
    public int hashCode() {
        return relativePath.hashCode() * 31 + content.hashCode();
    }
}
