/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.SkipException;
import org.testng.annotations.Test;

/**
 * Big roundtrip test of the jar lane (jc docs/concepts/lite-parse-model.md): the BUILT jars of jc and
 * jce are loaded from {@code target/*.jar} into {@link LiteProject}s, every unit is printed back to
 * Java source and re-parsed with the source parser, and the signatures (package, type name/kind,
 * fields, methods incl. params/return/throws) must match. This proves the whole chain
 * class-bytes → lite model → printed source → lite model is stable on real artifacts.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteJarRoundtripNGTest {

    private static Path findBuiltJar(String dir, String artifactPrefix) {
        for (String base : new String[]{".", "..", "../.."}) {
            final Path d = Path.of(base, dir);
            final Path target = d.resolve("target");
            if (!Files.isDirectory(target)) {
                continue;
            }
            try (var walk = Files.list(target)) {
                final Path found = walk.filter(p -> p.toString().endsWith(".jar"))
                        .filter(p -> p.getFileName().toString().startsWith(artifactPrefix))
                        .filter(p -> !p.getFileName().toString().contains("sources")
                                && !p.getFileName().toString().contains("SNAPSHOT"))
                        .findFirst().orElse(null);
                if (found != null) {
                    return found;
                }
            } catch (IOException e) {
                // try next base
            }
        }
        return null;
    }

    /**
     * Fallback when {@code mvn test} runs without a prior {@code mvn install}: the installed jar from
     * the local maven repository ({@code ~/.m2/repository/de/jare/jsoncasted/<artifact>/<version>/}).
     */
    private static Path findM2Jar(String artifact, String artifactPrefix) {
        final Path artifactDir = Path.of(System.getProperty("user.home"), ".m2", "repository",
                "de", "jare", "jsoncasted", artifact);
        if (!Files.isDirectory(artifactDir)) {
            return null;
        }
        try (var versions = Files.list(artifactDir)) {
            final List<Path> versionDirs = versions.filter(Files::isDirectory).sorted(Comparator.reverseOrder()).toList();
            for (Path v : versionDirs) {
                try (var files = Files.list(v)) {
                    final Path found = files.filter(p -> p.toString().endsWith(".jar"))
                            .filter(p -> p.getFileName().toString().startsWith(artifactPrefix))
                            .filter(p -> !p.getFileName().toString().contains("sources")
                                    && !p.getFileName().toString().contains("javadoc")
                                    && !p.getFileName().toString().contains("SNAPSHOT"))
                            .findFirst().orElse(null);
                    if (found != null) {
                        return found;
                    }
                }
            }
        } catch (IOException e) {
            // fall through
        }
        return null;
    }

    private static Path requireJar(Path built, String artifact, String artifactPrefix, String what) {
        if (built != null) {
            return built;
        }
        final Path m2 = findM2Jar(artifact, artifactPrefix);
        if (m2 != null) {
            return m2;
        }
        throw new SkipException("no built " + what + " jar (run mvn install first; ~/.m2 fallback empty) — skipping jar roundtrip");
    }

    @Test
    public void builtJcAndJceJarsRoundtripThroughPrintAndReparse() throws Exception {
        final Path jcJar = requireJar(findBuiltJar(".", "jsoncasted-"), "jsoncasted", "jsoncasted-", "jc");
        final Path jceJar = requireJar(findBuiltJar("../git_jsonCasted_edit", "jsoncasted-edit-"), "jsoncasted-edit",
                "jsoncasted-edit-", "jce");

        int compared = 0;
        for (Path jar : List.of(jcJar, jceJar)) {
            final LiteProject p = JavaLiteProjectService.loadJar(jar, jar.getFileName().toString());
            assertTrue(p.getUnits().size() > 50, "real jar content: " + p.getUnits().size() + " classes in " + jar);
            for (LiteCompilationUnit unit : p.getUnits()) {
                if (unit.getTypes().isEmpty()) {
                    continue; // module-info / package-info
                }
                final String printed = JavaLitePrinter.print(unit);
                final LiteCompilationUnit back = JavaLiteParserService.parse(printed);
                assertEquals(back.getPackageName(), unit.getPackageName(),
                        "package roundtrip for " + unit.getSourceFile());
                assertEquals(back.getTypes().size(), unit.getTypes().size(),
                        "type count roundtrip for " + unit.getSourceFile());
                final TypeDecl a = unit.getTypes().get(0);
                final TypeDecl b = back.getTypes().get(0);
                assertEquals(b.getName(), a.getName(), "type name roundtrip for " + unit.getSourceFile());
                assertEquals(b.getKind(), a.getKind(), "type kind roundtrip for " + unit.getSourceFile());
                assertEquals(sigFields(b), sigFields(a), "fields roundtrip for " + unit.getSourceFile());
                assertEquals(sigMethods(b), sigMethods(a), "methods roundtrip for " + unit.getSourceFile());
                compared++;
            }
        }
        System.out.println("[lite-roundtrip] compared units: " + compared
                + " (jc=" + jcJar.getFileName() + ", jce=" + jceJar.getFileName() + ")");
        assertTrue(compared > 200, "a real number of classes compared: " + compared);
    }

    private static List<String> sigFields(TypeDecl t) {
        final List<String> out = new ArrayList<>();
        for (FieldDecl f : t.getFields()) {
            out.add(f.getType() + " " + f.getName());
        }
        return out;
    }

    private static List<String> sigMethods(TypeDecl t) {
        final List<String> out = new ArrayList<>();
        for (MethodDecl m : t.getMethods()) {
            if ("<clinit>".equals(m.getName())) {
                continue;
            }
            final StringBuilder sb = new StringBuilder();
            sb.append(m.getReturnType()).append(' ').append(m.getName()).append('(');
            for (int i = 0; i < m.getParams().size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(m.getParams().get(i).getType());
            }
            sb.append(')');
            if (!m.getThrowsNames().isEmpty()) {
                sb.append(" throws ").append(String.join(",", m.getThrowsNames()));
            }
            out.add(sb.toString());
        }
        return out;
    }
}
