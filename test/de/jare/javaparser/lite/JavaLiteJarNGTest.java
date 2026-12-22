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
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.tools.ToolProvider;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the jar/classpath lane (jc docs/concepts/lite-parse-model.md): {@code .class} entries are
 * read at signature level into {@link LiteProject} units — no decompiler — and a sources+jars merge
 * resolves types across both. Uses a self-compiled jar plus a real jar from the local maven repo.
 *
 * @author Janusch Rentenatus
 */
public class JavaLiteJarNGTest {

    private static Path compileAndJar(Path dir) throws IOException {
        final Path srcDir = Files.createDirectories(dir.resolve("src/com/acme"));
        Files.writeString(srcDir.resolve("Widget.java"), """
                package com.acme;
                @Deprecated
                public class Widget extends Object implements Runnable {
                    public static final int MAGIC = 42;
                    private String name;
                    public Widget(String name) { this.name = name; }
                    public String getName() { return name; }
                    @Override
                    public void run() { }
                    public int add(int a, int b) throws IllegalArgumentException { return a + b; }
                }
                """);
        final Path classes = Files.createDirectories(dir.resolve("classes"));
        final int rc = ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "-d", classes.toString(), srcDir.resolve("Widget.java").toString());
        assertEquals(rc, 0, "test fixture compiles");
        final Path jar = dir.resolve("widget.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) {
            try (var walk = Files.walk(classes)) {
                for (Path c : walk.filter(p -> p.toString().endsWith(".class")).toList()) {
                    z.putNextEntry(new ZipEntry(classes.relativize(c).toString().replace('\\', '/')));
                    z.write(Files.readAllBytes(c));
                    z.closeEntry();
                }
            }
        }
        return jar;
    }

    @Test
    public void jarLoadsAsSignatureLevelProject() throws Exception {
        final Path jar = compileAndJar(Files.createTempDirectory("litejar"));
        final LiteProject p = JavaLiteProjectService.loadJar(jar, "widget");
        assertEquals(p.getUnits().size(), 1);
        final LiteCompilationUnit u = p.byFile("com/acme/Widget.class");
        assertNotNull(u);
        assertTrue(u.getErrors().isEmpty(), "class file reads clean: " + u.getErrors());
        assertEquals(u.getPackageName(), "com.acme");
        assertEquals(u.getTypes().size(), 1);
        final TypeDecl t = u.getTypes().get(0);
        assertEquals(t.getName(), "Widget");
        assertEquals(t.getKind(), TypeKind.CLASS);
        assertEquals(t.getModifiers(), List.of("public"));
        assertEquals(t.getAnnotations(), List.of("@Deprecated"));
        assertEquals(t.getImplementsNames(), List.of("java.lang.Runnable"));

        assertEquals(t.getFields().size(), 2);
        final FieldDecl magic = t.getFields().stream().filter(f -> f.getName().equals("MAGIC")).findFirst().orElseThrow();
        assertEquals(magic.getType(), "int");
        assertEquals(magic.getModifiers(), List.of("public", "static", "final"));
        assertEquals(magic.getInitializerRaw(), "42");

        assertTrue(t.getMethods().size() >= 3, "ctor + methods: " + t.getMethods().size());
        final MethodDecl add = t.getMethods().stream().filter(m -> m.getName().equals("add")).findFirst().orElseThrow();
        assertEquals(add.getReturnType(), "int");
        assertEquals(add.getParams().size(), 2);
        assertEquals(add.getParams().get(0).getType(), "int");
        assertEquals(add.getThrowsNames(), List.of("java.lang.IllegalArgumentException"));
        assertNull(add.getBodyRaw(), "no body from bytecode — signatures only");
        final MethodDecl ctor = t.getMethods().stream().filter(MethodDecl::isConstructor).findFirst().orElseThrow();
        assertTrue(ctor.isConstructor());
        assertNull(ctor.getReturnType());
        assertEquals(ctor.getParams().get(0).getType(), "java.lang.String"); // bytecode carries FQNs

        assertSame(p.byFqn("com.acme.Widget"), t);
        assertSame(p.resolveType("Widget", null), t);
    }

    @Test
    public void realMavenJarLoadsSignatures() throws Exception {
        final Path testng = findJar("testng");
        assertNotNull(testng, "testng jar in local m2 repo");
        final LiteProject p = JavaLiteProjectService.loadJar(testng, "testng");
        assertTrue(p.getUnits().size() > 100, "many classes: " + p.getUnits().size());
        final TypeDecl test = p.byFqn("org.testng.annotations.Test");
        assertNotNull(test, "org.testng.annotations.Test found");
        assertEquals(test.getKind(), TypeKind.ANNOTATION_TYPE);
        assertTrue(p.totalErrors() <= p.getUnits().size() / 10, "few recovery errors: " + p.totalErrors());
    }

    @Test
    public void sourcesAndJarsMergeIntoOneIndexedProject() throws Exception {
        final Path dir = Files.createTempDirectory("litemerge");
        final Path src = Files.createDirectories(dir.resolve("src/demo"));
        Files.writeString(src.resolve("App.java"), """
                package demo;
                import org.testng.annotations.Test;
                public class App {
                    @Test
                    public void t() { }
                }
                """);
        final Path testng = findJar("testng");
        final LiteProject p = JavaLiteProjectService.loadSourcesAndJars(dir.resolve("src"), List.of(testng), "merged");
        assertNotNull(p.byFqn("demo.App"));
        assertNotNull(p.byFqn("org.testng.annotations.Test"));
        final LiteCompilationUnit app = p.byFqn("demo.App") == null ? null : p.byFile("demo/App.java");
        assertSame(p.resolveType("Test", app), p.byFqn("org.testng.annotations.Test"),
                "import from the jar resolves across the merge");
    }

    /**
     * Regression (whitebox review A3): one corrupt .class entry in a jar must not abort the whole
     * jar load — the entry is skipped with a warning and the remaining classes still load.
     */
    @Test
    public void corruptClassEntryIsSkippedWithWarning() throws Exception {
        final Path dir = Files.createTempDirectory("litejarcorrupt");
        final Path jar = compileAndJar(dir);
        try (var fs = java.nio.file.FileSystems.newFileSystem(jar)) {
            Files.write(fs.getPath("/com/acme/Broken.class"), new byte[] { 1, 2, 3, 4, 5 });
        }
        final LiteProject p = JavaLiteProjectService.loadJar(jar, "corrupt");
        assertEquals(p.getUnits().size(), 1, "only the good class loaded: " + p.getUnits());
        assertNotNull(p.byFqn("com.acme.Widget"));
        assertTrue(p.getWarnings().stream().anyMatch(w -> w.contains("skipping unreadable class entry")
                && w.contains("Broken.class")), "warning about the corrupt entry: " + p.getWarnings());
    }

    /**
     * Regression (whitebox review A4): when two jars on the classpath carry the same class entry,
     * the merge must say so (last wins) instead of silently overwriting the first.
     */
    @Test
    public void duplicateClassEntryAcrossJarsWarns() throws Exception {
        final Path dir = Files.createTempDirectory("litejardup");
        final Path jar1 = compileAndJar(dir.resolve("a"));
        final Path jar2 = compileAndJar(dir.resolve("b"));
        final Path src = Files.createDirectories(dir.resolve("src"));
        final LiteProject p = JavaLiteProjectService.loadSourcesAndJars(src, List.of(jar1, jar2), "dup");
        assertNotNull(p.byFqn("com.acme.Widget"));
        assertTrue(p.getWarnings().stream().anyMatch(w -> w.contains("duplicate class entry across jars")
                && w.contains("com/acme/Widget.class")), "duplicate warning: " + p.getWarnings());
    }

    private static Path findJar(String name) {
        final Path m2 = Path.of(System.getProperty("user.home"), ".m2", "repository");
        if (!Files.isDirectory(m2)) {
            return null;
        }
        try (var walk = Files.walk(m2)) {
            return walk.filter(p -> p.toString().endsWith(".jar") && p.getFileName().toString().startsWith(name)
                    && !p.getFileName().toString().contains("sources") && !p.getFileName().toString().contains("javadoc"))
                    .findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }
}
