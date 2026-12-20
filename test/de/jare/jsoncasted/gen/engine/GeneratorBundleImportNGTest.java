/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.TemplateNode;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.project.BundleDescriptor;
import de.jare.jsoncasted.project.BundleImport;
import de.jare.jsoncasted.project.BundleImportResolver;
import de.jare.jsoncasted.project.BundleResolver;
import de.jare.jsoncasted.project.ProjectFileService;
import de.jare.jsoncasted.project.ResolvedBundle;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of generator imports from a base bundle (generator-as-model.md §4, generation-levels.md §2):
 * {@link GeneratorSets#loadForBundle} resolves the bundle's {@code .woodbundle.json} imports through a
 * {@link BundleResolver}, indexes the imported bundles' {@code gen} partitions by generator NAME with
 * own-bundle override priority, and registers every {@code _woodObjectId} template fragment under
 * {@code self::id} / {@code <bundle>::id} / {@code <fileBase>::id} so a {@code RefNode} in the own
 * bundle can pull a fragment from the base bundle. Unresolved imports warn but never block.
 *
 * @author Janusch Rentenatus
 */
public class GeneratorBundleImportNGTest {

    public static class A {
        public String title;
    }

    private static JsonModelDescriptor classModel() {
        final JsonModel m = new JsonModel("bundleImportTest");
        m.addBasicModel();
        final JsonClass a = m.newJsonReflectIndividually(A.class, "de.jare.demo.A");
        a.addField("title", m.getJsonClass("String"));
        return m.describe();
    }

    // ---------------------------------------------------------------------------------------------
    // fixture: project with baseBundle (gen: m2-base + shared) and ownBundle importing it
    // ---------------------------------------------------------------------------------------------

    /** gen doc of the BASE bundle: set "m2-base", its body references its own fragment via self::7. */
    private static final String BASE_GEN_JSON = """
            {
              "_class": "de.jare.jsoncasted.gen.GeneratorSet",
              "_woodDefinitions": [
                { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodObjectId": 7, "text": ["// base fragment"] },
                { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodObjectId": 8, "text": ["public class ${simpleName} {"] },
                { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodObjectId": 9, "text": ["}"] },
                { "_class": "de.jare.jsoncasted.gen.RefNode", "_woodObjectId": 10, "link": "self::7" },
                { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodObjectId": 4,
                  "thenBody": [
                    { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodLink": "self::8" },
                    { "_class": "de.jare.jsoncasted.gen.RefNode", "_woodLink": "self::10" },
                    { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodLink": "self::9" }
                  ],
                  "elseBody": [] }
              ],
              "_woodObjectId": 1,
              "name": "m2-base",
              "imports": [],
              "rules": [
                { "_class": "de.jare.jsoncasted.gen.GeneratorRule", "kind": "CLASS", "sets": [], "params": [],
                  "generators": [
                    { "_class": "de.jare.jsoncasted.gen.Generator", "name": "body",
                      "body": { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodLink": "self::4" } }
                  ] }
              ]
            }
            """;

    /** gen doc of the BASE bundle: set "shared" (the override loser). */
    private static final String BASE_SHARED_JSON = """
            {
              "_class": "de.jare.jsoncasted.gen.GeneratorSet",
              "_woodDefinitions": [
                { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodObjectId": 5, "text": ["// base shared"] },
                { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodObjectId": 4,
                  "thenBody": [ { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodLink": "self::5" } ], "elseBody": [] }
              ],
              "_woodObjectId": 1,
              "name": "shared",
              "imports": [],
              "rules": [
                { "_class": "de.jare.jsoncasted.gen.GeneratorRule", "kind": "CLASS", "sets": [], "params": [],
                  "generators": [
                    { "_class": "de.jare.jsoncasted.gen.Generator", "name": "body",
                      "body": { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodLink": "self::4" } }
                  ] }
              ]
            }
            """;

    /** gen doc of the OWN bundle: set "m2-own", its body references the BASE fragment via baseBundle::7. */
    private static final String OWN_GEN_JSON = """
            {
              "_class": "de.jare.jsoncasted.gen.GeneratorSet",
              "_woodDefinitions": [
                { "_class": "de.jare.jsoncasted.gen.RefNode", "_woodObjectId": 7, "link": "baseBundle::7" },
                { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodObjectId": 8, "text": ["public class ${simpleName} {"] },
                { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodObjectId": 9, "text": ["}"] },
                { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodObjectId": 4,
                  "thenBody": [
                    { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodLink": "self::8" },
                    { "_class": "de.jare.jsoncasted.gen.RefNode", "_woodLink": "self::7" },
                    { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodLink": "self::9" }
                  ],
                  "elseBody": [] }
              ],
              "_woodObjectId": 1,
              "name": "m2-own",
              "imports": [],
              "rules": [
                { "_class": "de.jare.jsoncasted.gen.GeneratorRule", "kind": "CLASS", "sets": [], "params": [],
                  "generators": [
                    { "_class": "de.jare.jsoncasted.gen.Generator", "name": "body",
                      "body": { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodLink": "self::4" } }
                  ] }
              ]
            }
            """;

    /** gen doc of the OWN bundle keyed to the import alias: RefNode link "seed::7" (import key "seed"). */
    private static final String OWN_GEN_KEYED_JSON = OWN_GEN_JSON.replace("baseBundle::7", "seed::7");

    /** gen doc of the OWN bundle: set "shared" (the override winner). */
    private static final String OWN_SHARED_JSON = """
            {
              "_class": "de.jare.jsoncasted.gen.GeneratorSet",
              "_woodDefinitions": [
                { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodObjectId": 5, "text": ["// own shared"] },
                { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodObjectId": 4,
                  "thenBody": [ { "_class": "de.jare.jsoncasted.gen.EmitNode", "_woodLink": "self::5" } ], "elseBody": [] }
              ],
              "_woodObjectId": 1,
              "name": "shared",
              "imports": [],
              "rules": [
                { "_class": "de.jare.jsoncasted.gen.GeneratorRule", "kind": "CLASS", "sets": [], "params": [],
                  "generators": [
                    { "_class": "de.jare.jsoncasted.gen.Generator", "name": "body",
                      "body": { "_class": "de.jare.jsoncasted.gen.IfNode", "_woodLink": "self::4" } }
                  ] }
              ]
            }
            """;

    private static Path writeBundle(Path projectRoot, String name, List<BundleImport> imports,
            Map<String, String> genFiles) throws Exception {
        final Path bundleDir = Files.createDirectories(projectRoot.resolve(name));
        final BundleDescriptor bd = new BundleDescriptor();
        bd.setName(name);
        bd.setMain("m.json");
        bd.setFiles(List.of("m.json"));
        bd.setImports(imports);
        new ProjectFileService().saveBundleDescriptor(bundleDir.toFile(), bd);
        final Path gen = Files.createDirectories(bundleDir.resolve("gen"));
        for (Map.Entry<String, String> e : genFiles.entrySet()) {
            Files.writeString(gen.resolve(e.getKey()), e.getValue());
        }
        return bundleDir;
    }

    /** Resolver over the temp project: PATH channel resolves relative to the importing bundle folder. */
    private static BundleResolver projectResolver(Path importingBundleDir) {
        return new BundleResolver() {
            @Override
            public ResolvedBundle resolve(BundleImport entry) {
                if (entry.getPath() != null) {
                    final File f = importingBundleDir.resolve(entry.getPath()).normalize().toFile();
                    if (f.isDirectory()) {
                        return new ResolvedBundle(entry, BundleImportResolver.Channel.PATH, f, null);
                    }
                }
                return new ResolvedBundle(entry, BundleImportResolver.Channel.UNRESOLVED, null,
                        "no bundle '" + entry.getBundle() + "' reachable");
            }

            @Override
            public Optional<File> findBundleByName(String name) {
                return Optional.empty();
            }
        };
    }

    private static GeneratorSets.GenIndex ownIndex(Path ownBundleDir) {
        return GeneratorSets.loadForBundle(ownBundleDir, projectResolver(ownBundleDir));
    }

    private Path projectWithBundles() throws Exception {
        final Path root = Files.createTempDirectory("genbundle");
        writeBundle(root, "baseBundle", List.of(),
                Map.of("base-gen.json", BASE_GEN_JSON, "base-shared.json", BASE_SHARED_JSON));
        return root;
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    public void loadForBundleIndexesOwnAndImportedGenPartitions() throws Exception {
        final Path root = projectWithBundles();
        final Path own = writeBundle(root, "ownBundle",
                List.of(new BundleImport("baseBundle", "../baseBundle", null)),
                Map.of("own-gen.json", OWN_GEN_JSON, "own-shared.json", OWN_SHARED_JSON));

        final GeneratorSets.GenIndex index = ownIndex(own);
        assertTrue(index.setsByName().containsKey("m2-base"), "set from the BASE bundle indexed: " + index.setsByName().keySet());
        assertTrue(index.setsByName().containsKey("m2-own"), "own set indexed");
        assertTrue(index.setsByName().containsKey("shared"), "shared set present");
        assertTrue(index.warnings().stream().anyMatch(w -> w.contains("shared") && w.contains("overrides")),
                "override of the imported 'shared' is warned: " + index.warnings());

        final TemplateNode frag = index.fragments().get("baseBundle::7");
        assertNotNull(frag, "base fragment registered under the bundle namespace key: " + index.fragments().keySet());
        assertNotNull(index.fragments().get("self::7"), "self key registered");
        assertNotNull(index.fragments().get("base-gen::7"), "file-base key registered");
    }

    @Test
    public void ownBundleOverridesImportedGeneratorWithSameName() throws Exception {
        final Path root = projectWithBundles();
        final Path own = writeBundle(root, "ownBundle",
                List.of(new BundleImport("baseBundle", "../baseBundle", null)),
                Map.of("own-shared.json", OWN_SHARED_JSON));

        final JsonModelDescriptor d = classModel();
        d.setGenerators(new HashMap<>(Map.of("classes", "shared")));
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, ownIndex(own));
        assertEquals(artifacts.size(), 1);
        assertTrue(artifacts.get(0).getContent().contains("// own shared"),
                "own bundle's document wins the override: " + artifacts.get(0).getContent());
        assertFalse(artifacts.get(0).getContent().contains("// base shared"));
    }

    @Test
    public void unresolvedImportWarnsButDoesNotBlock() throws Exception {
        final Path root = Files.createTempDirectory("genbundle2");
        final Path own = writeBundle(root, "ownBundle",
                List.of(new BundleImport("ghostBundle", "../ghostBundle", null)),
                Map.of("own-gen.json", OWN_GEN_JSON));

        final GeneratorSets.GenIndex index = ownIndex(own);
        assertTrue(index.setsByName().containsKey("m2-own"), "own sets still load");
        assertTrue(index.warnings().stream().anyMatch(w -> w.contains("ghostBundle") && w.contains("unresolved")),
                "unresolved import is a warning, not an error: " + index.warnings());

        final JsonModelDescriptor d = classModel();
        d.setGenerators(new HashMap<>(Map.of("classes", "m2-own")));
        // the cross-bundle ref dangles (base not loaded) -> loud GenException, not silent skip
        assertThrows(GenException.class, () -> new GeneratorEngine().generate(d, index));
    }

    @Test
    public void engineResolvesKeyAndRefFragmentFromBaseBundle() throws Exception {
        final Path root = projectWithBundles();
        final Path own = writeBundle(root, "ownBundle",
                List.of(new BundleImport("baseBundle", "../baseBundle", null)),
                Map.of("own-gen.json", OWN_GEN_JSON));

        final JsonModelDescriptor d = classModel();
        d.setGenerators(new HashMap<>(Map.of("classes", "m2-own")));
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, ownIndex(own));
        assertEquals(artifacts.size(), 1, "key 'm2-own' resolved, one class artifact: " + artifacts);
        final String content = artifacts.get(0).getContent();
        assertTrue(content.contains("public class A {"), content);
        assertTrue(content.contains("// base fragment"),
                "RefNode 'baseBundle::7' pulled the fragment from the imported base bundle: " + content);
    }

    /**
     * The import {@code key} aliases the gen partition's namespace: fragments of the imported bundle
     * register under {@code key::id} (not {@code bundleName::id}), so a RefNode with {@code "seed::7"}
     * resolves when the import carries key "seed".
     */
    @Test
    public void importKeyAliasesTheGenPartitionNamespace() throws Exception {
        final Path root = projectWithBundles();
        final BundleImport imp = new BundleImport("baseBundle", "../baseBundle", null);
        imp.setKey("seed");
        final Path own = writeBundle(root, "ownBundle", List.of(imp), Map.of("own-keyed.json", OWN_GEN_KEYED_JSON));

        final GeneratorSets.GenIndex index = ownIndex(own);
        assertNotNull(index.fragments().get("seed::7"), "fragment under the import key: " + index.fragments().keySet());
        assertNull(index.fragments().get("baseBundle::7"), "bundle name is not the namespace when a key is set");
        assertTrue(index.setsByName().containsKey("m2-base"), "set names are unaffected by the key");

        final JsonModelDescriptor d = classModel();
        d.setGenerators(new HashMap<>(Map.of("classes", "m2-own")));
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, index);
        assertTrue(artifacts.get(0).getContent().contains("// base fragment"),
                "RefNode 'seed::7' resolved through the import key: " + artifacts.get(0).getContent());
    }

    @Test
    public void baseBundleSetRunsWithItsOwnSelfFragmentLinks() throws Exception {
        final Path root = projectWithBundles();
        final Path own = writeBundle(root, "ownBundle",
                List.of(new BundleImport("baseBundle", "../baseBundle", null)),
                Map.of());

        final JsonModelDescriptor d = classModel();
        d.setGenerators(new HashMap<>(Map.of("classes", "m2-base")));
        final List<GenArtifact> artifacts = new GeneratorEngine().generate(d, ownIndex(own));
        assertEquals(artifacts.size(), 1);
        final String content = artifacts.get(0).getContent();
        assertTrue(content.contains("public class A {"), content);
        assertTrue(content.contains("// base fragment"), "self::7 ref resolved inside the base document: " + content);
    }
}
