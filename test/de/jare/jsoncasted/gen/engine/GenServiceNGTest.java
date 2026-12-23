/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.project.BundleDescriptor;
import de.jare.jsoncasted.project.ProjectFileService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the headless generation core {@link GenService} (maven-plugin.md §3): temp project with
 * one bundle ({@code .woodbundle.json} + main {@code m.json} carrying {@code _woodModel} + model
 * description + {@code gen} partition). Asserts: M2 WHOLESALE into targetRootM2, M1a MERGE into
 * srcRootM1a with sidecar under .gen, combined GenRunReport, idempotent second run (OK, not
 * CREATED), and failOnError on a broken descriptor.
 *
 * @author Janusch Rentenatus
 */
public class GenServiceNGTest {

    /** minimal CLASS generator set: one file per type, body = a class shell. */
    private static final String POJO_GEN_JSON = """
            {
              "_class": "de.jare.jsoncasted.gen.GeneratorSet",
              "_woodObjectId": 1,
              "name": "pojo",
              "imports": [],
              "rules": [
                { "_class": "de.jare.jsoncasted.gen.GeneratorRule", "kind": "CLASS", "sets": [], "params": [],
                  "generators": [
                    { "_class": "de.jare.jsoncasted.gen.Generator", "name": "body",
                      "body": { "_class": "de.jare.jsoncasted.gen.EmitNode",
                               "text": ["public class ${simpleName} {\\n}\\n"] } }
                  ] }
              ]
            }
            """;

    private static String replaceOnce(String s, String old, String replacement) {
        int i = s.indexOf(old);
        assertTrue(i >= 0, "anchor missing: " + old);
        return s.substring(0, i) + replacement + s.substring(i + old.length());
    }

    /** The model fixture (test_assets/assets/read/jsonconfig_5args_model.json) with a generators map
     *  and one enum type in enumsRepo, so both level modes fire. */
    private static String patchedDescriptor() throws Exception {
        final Path fixture = Path.of("assets", "read", "jsonconfig_5args_model.json");
        assertTrue(Files.isRegularFile(fixture), "fixture missing: " + fixture.toAbsolutePath());
        String d = Files.readString(fixture, StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertTrue(d.contains("\"modelName\""), "fixture shape changed");
        // generators map: classes + enums resolve to the bundle's "pojo" set
        d = replaceOnce(d, "\"modelName\"", "\"generators\": { \"classes\": \"pojo\", \"enums\": \"pojoenum\" },\n  \"modelName\"");
        // one enum type in enumsRepo -> MERGE artifact
        d = replaceOnce(d, "\"enumsRepo\": {\n    \"repoName\": \"\"\n  }",
                "\"enumsRepo\": {\n    \"repoName\": \"de.jare.demo\",\n    \"contents\": [\n"
                        + "      { \"_class\": \"de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor\",\n"
                        + "        \"typeName\": \"de.jare.demo.TarifArt\", \"origin\": \"OWN\" }\n"
                        + "    ]\n  }");
        assertTrue(d.contains("TarifArt"), "enum injection failed");
        assertTrue(d.contains("\"generators\""), "generators map injection failed");
        return d;
    }

    private static Path writeBundle(Path root) throws Exception {
        final Path bundleDir = Files.createDirectories(root.resolve("bundle"));
        final BundleDescriptor bd = new BundleDescriptor();
        bd.setName("bundle");
        bd.setMain("m.json");
        bd.setFiles(List.of("m.json"));
        new ProjectFileService().saveBundleDescriptor(bundleDir.toFile(), bd);
        Files.writeString(bundleDir.resolve("m.json"), "{ \"_woodModel\": { \"fileName\": \"model/desc.json\" } }",
                StandardCharsets.UTF_8);
        final Path modelDir = Files.createDirectories(bundleDir.resolve("model"));
        Files.writeString(modelDir.resolve("desc.json"), patchedDescriptor(), StandardCharsets.UTF_8);
        final Path genDir = Files.createDirectories(bundleDir.resolve("gen"));
        Files.writeString(genDir.resolve("pojo.json"), POJO_GEN_JSON, StandardCharsets.UTF_8);
        Files.writeString(genDir.resolve("pojoenum.json"),
                POJO_GEN_JSON.replace("\"name\": \"pojo\"", "\"name\": \"pojoenum\""),
                StandardCharsets.UTF_8);
        return bundleDir;
    }

    private static GenService.GenOptions options(Path bundleDir, Path root) {
        return new GenService.GenOptions(bundleDir, root.toFile(),
                root.resolve("out-m2").toFile(), root.resolve("src").toFile(),
                root.resolve(".gen").toFile(), "UTF-8", true, false, null);
    }

    @Test
    public void runGenWritesM2WholesaleAndM1aMergeWithSidecar() throws Exception {
        final Path root = Files.createTempDirectory("genservice");
        final Path bundleDir = writeBundle(root);
        final GenRunReport report = GenService.runGen(options(bundleDir, root));

        assertFalse(report.hasErrors(), report.toJson());
        assertEquals(report.getFiles().size(), 5, report.toJson());
        // M2: ConfigRoot.java wholesale into out-m2
        final Path m2File = root.resolve("out-m2/de/jare/jsonconfig/item/ConfigRoot.java");
        assertTrue(Files.isRegularFile(m2File), "M2 artifact missing: " + m2File);
        assertTrue(Files.readString(m2File).contains("public class ConfigRoot"), "M2 content");
        // M1a: TarifArt.java via MERGE into src + sidecar under .gen
        final Path m1aFile = root.resolve("src/de/jare/demo/TarifArt.java");
        assertTrue(Files.isRegularFile(m1aFile), "M1a artifact missing: " + m1aFile);
        assertTrue(Files.readString(m1aFile).contains("public class TarifArt"), "M1a content");
        assertTrue(Files.isRegularFile(root.resolve(".gen/de/jare/demo/TarifArt.java.base")),
                "sidecar missing");
        final GenRunReport.FileReport m1a = report.getFiles().stream()
                .filter(f -> f.getRelativePath().contains("TarifArt")).findFirst().orElseThrow();
        assertEquals(m1a.getMode(), OverwriteMode.MERGE);
        assertEquals(m1a.getStatus(), GenRunReport.Status.CREATED, "first run creates the M1a file");

        // second run: M1a now merges against the sidecar -> OK (not CREATED), M2 still OK
        final GenRunReport report2 = GenService.runGen(options(bundleDir, root));
        assertFalse(report2.hasErrors(), report2.toJson());
        final GenRunReport.FileReport m1aAgain = report2.getFiles().stream()
                .filter(f -> f.getRelativePath().contains("TarifArt")).findFirst().orElseThrow();
        assertEquals(m1aAgain.getStatus(), GenRunReport.Status.OK, "second run merges against sidecar");
    }

    @Test
    public void runGenFailsOnValidationErrorWhenFailOnError() throws Exception {
        final Path root = Files.createTempDirectory("genservice2");
        final Path bundleDir = writeBundle(root);
        // break the descriptor: blank modelName (BlankModelNameValidator -> ERROR)
        final Path desc = bundleDir.resolve("model/desc.json");
        String d = Files.readString(desc, StandardCharsets.UTF_8);
        d = d.replaceFirst("\"modelName\": \"[^\"]*\"", "\"modelName\": \"\"");
        Files.writeString(desc, d, StandardCharsets.UTF_8);
        assertThrows(GenException.class, () -> GenService.runGen(options(bundleDir, root)));
    }
}
