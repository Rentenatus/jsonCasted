/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.mvn;

/**
 * One {@code <dependency>} of a Maven POM: coordinates with properties already substituted, plus
 * scope/optionality as read. {@code version} may stay null when the POM relies on dependencyManagement
 * (v1 does not resolve dependencyManagement — such deps are reported as warnings).
 *
 * @author Janusch Rentenatus
 */
public class PomDependency {

    private String groupId;
    private String artifactId;
    private String version;
    private String scope = "compile";
    private boolean optional;
    private String type = "jar";

    public String getGroupId() {
        return groupId;
    }

    public void setGroupId(String groupId) {
        this.groupId = groupId;
    }

    public String getArtifactId() {
        return artifactId;
    }

    public void setArtifactId(String artifactId) {
        this.artifactId = artifactId;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
    }

    public boolean isOptional() {
        return optional;
    }

    public void setOptional(boolean optional) {
        this.optional = optional;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    /** Local-repository path of the artifact jar: {@code group/artifact/version/artifact-version.jar}. */
    public String m2JarPath() {
        return groupId.replace('.', '/') + "/" + artifactId + "/" + version + "/" + artifactId + "-" + version + ".jar";
    }

    @Override
    public String toString() {
        return groupId + ":" + artifactId + ":" + version + " (" + scope + ")";
    }
}
