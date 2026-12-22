/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import de.jare.javaparser.mvn.MavenPomReader;
import de.jare.javaparser.mvn.PomDependency;
import de.jare.javaparser.mvn.PomInfo;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads a whole source tree into memory as lite models (concept: jc
 * docs/concepts/lite-parse-model.md): every {@code *.java} below the source root is parsed with
 * {@link JavaLiteParserService} (recovery errors stay in the units, loading never fails on broken
 * files) and indexed into a {@link LiteProject}. {@code module-info.java} / {@code package-info.java}
 * parse as units without types.
 *
 * @author Janusch Rentenatus
 */
public final class JavaLiteProjectService {

    private JavaLiteProjectService() {
    }

    /**
     * Loads all {@code *.java} files below {@code sourceRoot} (sorted by relative path for
     * determinism) into a {@link LiteProject}.
     *
     * @param sourceRoot the source root (e.g. {@code src/main/java}), must be a directory
     * @param projectName display name of the project
     * @return the indexed project, never null
     */
    public static LiteProject loadProject(Path sourceRoot, String projectName) throws IOException {
        final LiteProject project = new LiteProject();
        project.setName(projectName);
        project.setSourceRoot(sourceRoot.toAbsolutePath().normalize().toString());
        try (Stream<Path> walk = Files.walk(sourceRoot)) {
            for (Path f : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                final String rel = sourceRoot.toAbsolutePath().normalize().relativize(f.toAbsolutePath().normalize())
                        .toString().replace('\\', '/');
                final String src = Files.readString(f);
                project.addUnit(JavaLiteParserService.parse(src), rel);
            }
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return project;
    }

    /**
     * Loads a jar/zip as a {@link LiteProject}: every {@code *.class} entry is read at signature
     * level ({@link JavaLiteClassFileReader}) — no decompiler, bodies stay opaque. The entry name
     * ({@code a/b/C.class}) becomes the unit's {@code sourceFile}; {@code module-info.class} and
     * {@code package-info.class} parse as units without types.
     */
    public static LiteProject loadJar(Path jarFile, String projectName) throws IOException {
        final LiteProject project = new LiteProject();
        project.setName(projectName);
        project.setSourceRoot(jarFile.toAbsolutePath().normalize().toString());
        try (ZipFile zip = new ZipFile(jarFile.toFile())) {
            final List<? extends ZipEntry> entries = zip.stream()
                    .filter(e -> !e.isDirectory() && e.getName().endsWith(".class"))
                    .sorted((a, b) -> a.getName().compareTo(b.getName())).toList();
            for (ZipEntry e : entries) {
                try (var in = zip.getInputStream(e)) {
                    final LiteCompilationUnit u = JavaLiteClassFileReader.read(in.readAllBytes(), e.getName());
                    if (u.getTypes().isEmpty() && !u.getErrors().isEmpty()) {
                        // reader recovered into error nodes only — the entry is not a readable class file
                        throw new IllegalArgumentException(u.getErrors().get(0).getMessage());
                    }
                    project.addUnit(u, e.getName());
                } catch (Exception ex) {
                    // one corrupt/truncated .class must not kill the whole jar load
                    project.getWarnings().add("skipping unreadable class entry " + e.getName() + ": " + ex);
                }
            }
        }
        return project;
    }

    /**
     * Loads sources AND classpath jars into one project (the server's full view): source units plus
     * one unit per class of every jar, all indexed together, so {@link LiteProject#resolveType} works
     * across source and binary dependencies.
     */
    public static LiteProject loadSourcesAndJars(Path sourceRoot, List<Path> jars, String projectName)
            throws IOException {
        final LiteProject project = loadProject(sourceRoot, projectName);
        for (Path jar : jars) {
            final LiteProject jarProject = loadJar(jar, projectName + ":" + jar.getFileName());
            for (LiteCompilationUnit u : jarProject.getUnits()) {
                if (project.byFile(u.getSourceFile()) != null) {
                    project.getWarnings().add("duplicate class entry across jars, last wins: " + u.getSourceFile());
                }
                project.addUnit(u, u.getSourceFile());
            }
        }
        return project;
    }

    /**
     * Loads a Maven project into one {@link LiteProject}: the POM (jc
     * docs/concepts/lite-parse-model.md, step 9 — the mvn lane) gives source directory and
     * dependencies; sources load from {@code src/main/java} (or the POM's
     * {@code build/sourceDirectory}) and every resolvable dependency jar from the local
     * {@code ~/.m2/repository} loads at signature level. Missing jars/versions land in
     * {@link LiteProject#getWarnings()}, never fail the load.
     *
     * @param pomFile path to {@code pom.xml}
     * @param includeTestScope also load {@code test}-scoped dependencies
     */
    public static LiteProject loadMavenProject(Path pomFile, boolean includeTestScope) throws IOException {
        final PomInfo pom = MavenPomReader.read(pomFile);
        final Path pomDir = pomFile.toAbsolutePath().normalize().getParent();
        final String srcDir = pom.getSourceDirectory() != null && !pom.getSourceDirectory().isBlank()
                ? pom.getSourceDirectory() : "src/main/java";
        final Path sourceRoot = pomDir.resolve(srcDir).normalize();

        final LiteProject project = Files.isDirectory(sourceRoot)
                ? loadProject(sourceRoot, pom.coordinates())
                : new LiteProject();
        project.setName(pom.coordinates());
        project.setSourceRoot(sourceRoot.toString());

        // test structure: loaded together with the test-scoped dependencies (they are its classpath)
        if (includeTestScope) {
            final String testDir = pom.getTestSourceDirectory() != null && !pom.getTestSourceDirectory().isBlank()
                    ? pom.getTestSourceDirectory() : "src/test/java";
            final Path testRoot = pomDir.resolve(testDir).normalize();
            if (Files.isDirectory(testRoot)) {
                final LiteProject testProject = loadProject(testRoot, pom.coordinates() + ":test");
                for (LiteCompilationUnit u : testProject.getUnits()) {
                    project.addUnit(u, "test/" + u.getSourceFile());
                }
            }
        }

        final Path m2 = Path.of(System.getProperty("user.home"), ".m2", "repository");
        for (PomDependency dep : pom.getDependencies()) {
            if (!"jar".equals(dep.getType()) || dep.isOptional()) {
                continue;
            }
            if (!includeTestScope && "test".equals(dep.getScope())) {
                continue;
            }
            if (dep.getVersion() == null) {
                project.getWarnings().add("dependency " + dep + " has no version (dependencyManagement not"
                        + " resolved in v1) — skipped");
                continue;
            }
            final Path jar = m2.resolve(dep.m2JarPath());
            if (!Files.isRegularFile(jar)) {
                project.getWarnings().add("dependency jar not in local repo: " + jar);
                continue;
            }
            final LiteProject jarProject = loadJar(jar, pom.coordinates() + ":" + dep.getArtifactId());
            for (LiteCompilationUnit u : jarProject.getUnits()) {
                project.addUnit(u, dep.getArtifactId() + "/" + u.getSourceFile());
            }
        }
        return project;
    }
}
