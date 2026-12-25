/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.project.BundleDescriptor;
import de.jare.jsoncasted.project.GenRunProfile;
import de.jare.jsoncasted.project.ProjectFileService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the per-run generator parameterization (GenService.GenOptions modelFileName /
 * generatorKeyOverrides / onlyKeys, GenRunProfile in `.woodbundle.json` genRuns[], and
 * GenService.runGenProfile): onlyKeys restricts the run to the selected generator keys,
 * key overrides rebind a level repo to another set, the model file can be overridden, profiles
 * round-trip through the bundle descriptor and apply on top of base options.
 *
 * @author Janusch Rentenatus
 */
public class GenRunProfileNGTest {

    private static final String SET_JSON = """
            {
              "_class": "de.jare.jsoncasted.gen.GeneratorSet",
              "_woodObjectId": 1,
              "name": "%s",
              "imports": [],
              "rules": [
                { "_class": "de.jare.jsoncasted.gen.GeneratorRule", "kind": "CLASS", "sets": [], "params": [],
                  "generators": [
                    { "_class": "de.jare.jsoncasted.gen.Generator", "name": "body",
                      "body": { "_class": "de.jare.jsoncasted.gen.EmitNode",
                               "text": ["public class ${simpleName} { // %s\\n}\\n"] } }
                  ] }
              ]
            }
            """;

    private static String replaceOnce(String s, String old, String replacement) {
        int i = s.indexOf(old);
        assertTrue(i >= 0, "anchor missing: " + old);
        return s.substring(0, i) + replacement + s.substring(i + old.length());
    }

    private static String patchedDescriptor() throws Exception {
        final Path fixture = Path.of("assets", "read", "jsonconfig_5args_model.json");
        String d = Files.readString(fixture, StandardCharsets.UTF_8).replace("\r\n", "\n");
        d = replaceOnce(d, "\"modelName\"",
                "\"generators\": { \"classes\": \"pojo\", \"enums\": \"pojoenum\" },\n  \"modelName\"");
        d = replaceOnce(d, "\"enumsRepo\": {\n    \"repoName\": \"\"\n  }",
                "\"enumsRepo\": {\n    \"repoName\": \"de.jare.demo\",\n    \"contents\": [\n"
                        + "      { \"_class\": \"de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor\",\n"
                        + "        \"typeName\": \"de.jare.demo.TarifArt\", \"origin\": \"OWN\" }\n"
                        + "    ]\n  }");
        return d;
    }

    private static Path writeBundle(Path root, boolean withProfiles) throws Exception {
        final Path bundleDir = Files.createDirectories(root.resolve("bundle"));
        final BundleDescriptor bd = new BundleDescriptor();
        bd.setName("bundle");
        bd.setMain("m.json");
        bd.setFiles(List.of("m.json"));
        if (withProfiles) {
            final GenRunProfile m2only = new GenRunProfile();
            m2only.setName("m2only");
            m2only.setOnlyKeys(List.of("pojo"));
            final GenRunProfile enumAsPojo = new GenRunProfile();
            enumAsPojo.setName("enumAsPojo");
            enumAsPojo.setKeys(List.of(new GenRunProfile.KeyBinding("enums", "pojo")));
            bd.setGenRuns(List.of(m2only, enumAsPojo));
        }
        new ProjectFileService().saveBundleDescriptor(bundleDir.toFile(), bd);
        Files.writeString(bundleDir.resolve("m.json"), "{ \"_woodModel\": { \"fileName\": \"model/desc.json\" } }",
                StandardCharsets.UTF_8);
        final Path modelDir = Files.createDirectories(bundleDir.resolve("model"));
        Files.writeString(modelDir.resolve("desc.json"), patchedDescriptor(), StandardCharsets.UTF_8);
        Files.writeString(modelDir.resolve("desc2.json"), patchedDescriptor(), StandardCharsets.UTF_8);
        final Path genDir = Files.createDirectories(bundleDir.resolve("gen"));
        Files.writeString(genDir.resolve("pojo.json"), SET_JSON.formatted("pojo", "pojo"), StandardCharsets.UTF_8);
        Files.writeString(genDir.resolve("pojoenum.json"),
                SET_JSON.formatted("pojoenum", "pojoenum"), StandardCharsets.UTF_8);
        return bundleDir;
    }

    private static GenService.GenOptions options(Path bundleDir, Path root) {
        return new GenService.GenOptions(bundleDir, root.toFile(),
                root.resolve("out-m2").toFile(), root.resolve("src").toFile(),
                root.resolve(".gen").toFile(), "UTF-8", true, false, null);
    }

    private static GenService.GenOptions withOverrides(GenService.GenOptions base, String model,
            Map<String, String> keyOverrides, Set<String> onlyKeys) {
        return new GenService.GenOptions(base.bundleDir(), base.projectRoot(), base.targetRootM2(),
                base.srcRootM1a(), base.sidecarDir(), base.encoding(), base.failOnError(),
                base.agentMerge(), base.mergeAgent(), model, keyOverrides, onlyKeys);
    }

    @Test
    public void onlyKeysRestrictsRunToSelectedGeneratorSets() throws Exception {
        final Path root = Files.createTempDirectory("genprofile1");
        final Path bundleDir = writeBundle(root, false);
        // only "pojo": the enumsRepo (bound to "pojoenum") must not run -> no MERGE artifact
        final GenRunReport report = GenService.runGen(withOverrides(options(bundleDir, root),
                null, null, Set.of("pojo")));
        assertFalse(report.hasErrors(), report.toJson());
        assertTrue(report.getFiles().stream().noneMatch(f -> f.getRelativePath().contains("TarifArt")),
                "pojoenum must be skipped: " + report.toJson());
        assertTrue(report.getFiles().stream().anyMatch(f -> f.getRelativePath().contains("ConfigRoot")),
                "pojo must run: " + report.toJson());
        assertTrue(report.getFiles().stream().allMatch(f -> f.getMode() == OverwriteMode.WHOLESALE));
    }

    @Test
    public void generatorKeyOverridesRebindLevelRepoToAnotherSet() throws Exception {
        final Path root = Files.createTempDirectory("genprofile2");
        final Path bundleDir = writeBundle(root, false);
        // rebind enums -> "pojo": the MERGE artifact must carry the pojo marker, not pojoenum
        final GenRunReport report = GenService.runGen(withOverrides(options(bundleDir, root),
                null, Map.of("enums", "pojo"), null));
        assertFalse(report.hasErrors(), report.toJson());
        final Path m1aFile = root.resolve("src/de/jare/demo/TarifArt.java");
        assertTrue(Files.isRegularFile(m1aFile));
        assertTrue(Files.readString(m1aFile).contains("// pojo"), "enums repo must use the pojo set now");
    }

    @Test
    public void modelFileNameOverrideSelectsAnotherDescriptor() throws Exception {
        final Path root = Files.createTempDirectory("genprofile3");
        final Path bundleDir = writeBundle(root, false);
        final GenRunReport report = GenService.runGen(withOverrides(options(bundleDir, root),
                "model/desc2.json", null, null));
        assertFalse(report.hasErrors(), report.toJson());
        assertFalse(report.getFiles().isEmpty());
        // unknown model file -> GenException
        assertThrows(GenException.class, () -> GenService.runGen(
                withOverrides(options(bundleDir, root), "model/missing.json", null, null)));
    }

    @Test
    public void profilesRoundtripThroughBundleDescriptorAndApply() throws Exception {
        final Path root = Files.createTempDirectory("genprofile4");
        final Path bundleDir = writeBundle(root, true);
        // descriptor roundtrip: genRuns survive save/load
        final BundleDescriptor reloaded = new ProjectFileService().loadBundleDescriptor(bundleDir.toFile());
        assertEquals(reloaded.getGenRuns().size(), 2);
        assertNotNull(reloaded.genRun("m2only"));
        assertNull(reloaded.genRun("nope"));

        // runGenProfile "m2only": only the pojo set runs (no TarifArt MERGE artifact)
        final GenRunReport report = GenService.runGenProfile(options(bundleDir, root), "m2only");
        assertFalse(report.hasErrors(), report.toJson());
        assertTrue(report.getFiles().stream().noneMatch(f -> f.getRelativePath().contains("TarifArt")));
        assertTrue(report.getFiles().stream().anyMatch(f -> f.getRelativePath().contains("ConfigRoot")));

        // runGenProfile "enumAsPojo": key override from the profile rebinds enums -> pojo
        final GenRunReport report2 = GenService.runGenProfile(options(bundleDir, root), "enumAsPojo");
        final Path m1aFile = root.resolve("src/de/jare/demo/TarifArt.java");
        assertTrue(Files.isRegularFile(m1aFile));
        assertTrue(Files.readString(m1aFile).contains("// pojo"));

        // unknown profile -> GenException naming the declared ones
        assertThrows(GenException.class, () -> GenService.runGenProfile(options(bundleDir, root), "nope"));
    }
}
