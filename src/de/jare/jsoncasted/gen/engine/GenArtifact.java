/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.OverwriteMode;

/**
 * One generated file: relative path below the target root and the full content
 * (generated-header + package + imports + body). The {@code mode} decides the write semantics
 * (wjj generator-as-model.md §6): WHOLESALE (M2) overwrites, MERGE (M1a) goes through the
 * {@link MergeEngine} three-way merge. Derived from the level repo via
 * {@link GeneratorEngine#modeOfRepoKey} or from the generator set's settings.
 *
 * @author Janusch Rentenatus
 */

public class GenArtifact {

    private final String relativePath;
    private final String content;
    private OverwriteMode mode = OverwriteMode.WHOLESALE;

    public GenArtifact(String relativePath, String content) {
        this.relativePath = relativePath;
        this.content = content;
    }

    public GenArtifact(String relativePath, String content, OverwriteMode mode) {
        this.relativePath = relativePath;
        this.content = content;
        this.mode = mode == null ? OverwriteMode.WHOLESALE : mode;
    }

    public String getRelativePath() {
        return relativePath;
    }

    public String getContent() {
        return content;
    }

    public OverwriteMode getMode() {
        return mode;
    }

    public void setMode(OverwriteMode mode) {
        this.mode = mode == null ? OverwriteMode.WHOLESALE : mode;
    }

    @Override
    public String toString() {
        return relativePath + " (" + content.length() + " chars, " + mode + ")";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof GenArtifact other)) {
            return false;
        }
        return relativePath.equals(other.relativePath) && content.equals(other.content)
                && mode == other.mode;
    }

    @Override
    public int hashCode() {
        return (relativePath.hashCode() * 31 + content.hashCode()) * 31 + mode.hashCode();
    }
}
