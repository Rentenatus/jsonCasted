/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.mvn;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Reads one {@code pom.xml} into a {@link PomInfo} using the JDK-built-in DOM parser (no external
 * dependency — offline/whitebox). v1 scope: single POM, no reactor aggregation, no
 * dependencyManagement resolution; `${...}` placeholders are substituted from the POM's own
 * properties plus the project coordinates ({@code project.version} etc.) and the parent coordinates
 * as fallback for groupId/version.
 *
 * @author Janusch Rentenatus
 */
public final class MavenPomReader {

    private MavenPomReader() {
    }

    public static PomInfo read(Path pomFile) throws IOException {
        try {
            final DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(false);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); // XXE hardening
            final Document doc = f.newDocumentBuilder().parse(pomFile.toFile());
            return map(pomFile, doc.getDocumentElement());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("cannot parse POM " + pomFile + ": " + e.getMessage(), e);
        }
    }

    private static PomInfo map(Path pomFile, Element root) {
        final PomInfo info = new PomInfo();
        info.setPomFile(pomFile.toAbsolutePath().normalize().toString());
        info.setGroupId(childText(root, "groupId"));
        info.setArtifactId(childText(root, "artifactId"));
        info.setVersion(childText(root, "version"));
        info.setPackaging(text(childText(root, "packaging"), "jar"));
        info.setName(childText(root, "name"));
        final Element parent = child(root, "parent");
        if (parent != null) {
            info.setParentGroupId(childText(parent, "groupId"));
            info.setParentArtifactId(childText(parent, "artifactId"));
            info.setParentVersion(childText(parent, "version"));
            if (info.getGroupId() == null) {
                info.setGroupId(info.getParentGroupId());
            }
            if (info.getVersion() == null) {
                info.setVersion(info.getParentVersion());
            }
        }
        final Element props = child(root, "properties");
        if (props != null) {
            final NodeList children = props.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                final Node n = children.item(i);
                if (n instanceof Element e && !e.getTagName().isBlank()) {
                    info.getProperties().put(e.getTagName(), e.getTextContent().trim());
                }
            }
        }
        // built-ins for substitution
        final String basedir = pomFile.toAbsolutePath().normalize().getParent().toString();
        info.getProperties().putIfAbsent("project.basedir", basedir);
        info.getProperties().putIfAbsent("pom.basedir", basedir);
        info.getProperties().putIfAbsent("basedir", basedir);
        info.getProperties().putIfAbsent("project.groupId", info.getGroupId());
        info.getProperties().putIfAbsent("project.artifactId", info.getArtifactId());
        info.getProperties().putIfAbsent("project.version", info.getVersion());
        info.getProperties().putIfAbsent("pom.groupId", info.getGroupId());
        info.getProperties().putIfAbsent("pom.version", info.getVersion());

        final Element deps = child(root, "dependencies");
        if (deps != null) {
            for (Element d : children(deps, "dependency")) {
                final PomDependency dep = new PomDependency();
                dep.setGroupId(subst(childText(d, "groupId"), info));
                dep.setArtifactId(subst(childText(d, "artifactId"), info));
                dep.setVersion(subst(childText(d, "version"), info));
                dep.setScope(text(childText(d, "scope"), "compile"));
                dep.setOptional("true".equals(childText(d, "optional")));
                dep.setType(text(childText(d, "type"), "jar"));
                info.getDependencies().add(dep);
            }
        }
        final Element modules = child(root, "modules");
        if (modules != null) {
            for (Element m : children(modules, "module")) {
                info.getModules().add(m.getTextContent().trim());
            }
        }
        final Element build = child(root, "build");
        if (build != null) {
            info.setSourceDirectory(subst(childText(build, "sourceDirectory"), info));
            info.setTestSourceDirectory(subst(childText(build, "testSourceDirectory"), info));
        }
        return info;
    }

    /** Substitutes {@code ${name}} from the POM properties (single pass, unknown stays as-is). */
    static String subst(String value, PomInfo info) {
        if (value == null) {
            return null;
        }
        String result = value;
        int guard = 0;
        while (result.contains("${") && guard++ < 10) {
            final int start = result.indexOf("${");
            final int end = result.indexOf('}', start);
            if (end < 0) {
                break;
            }
            final String key = result.substring(start + 2, end);
            final String replacement = info.getProperties().get(key);
            if (replacement == null) {
                break; // unknown property — keep as-is
            }
            result = result.substring(0, start) + replacement + result.substring(end + 1);
        }
        return result;
    }

    private static Element child(Element parent, String tag) {
        final NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            final Node n = children.item(i);
            if (n instanceof Element e && e.getTagName().equals(tag)) {
                return e;
            }
        }
        return null;
    }

    private static String childText(Element parent, String tag) {
        final Element e = child(parent, tag);
        return e == null ? null : e.getTextContent().trim();
    }

    private static java.util.List<Element> children(Element parent, String tag) {
        final java.util.List<Element> out = new java.util.ArrayList<>();
        final NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            final Node n = children.item(i);
            if (n instanceof Element e && e.getTagName().equals(tag)) {
                out.add(e);
            }
        }
        return out;
    }

    private static String text(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
