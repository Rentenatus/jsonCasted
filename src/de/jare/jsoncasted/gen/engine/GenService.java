/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.lang.JsonBundle;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptorReader;
import de.jare.jsoncasted.project.BundleImportResolver;
import de.jare.jsoncasted.project.BundleResolver;
import de.jare.jsoncasted.validation.core.ValidationResult;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationRunner;
import de.jare.jsoncasted.validation.descriptor.descdefault.CoreDescriptorValidatorContributor;

import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Headless generation core (jc, no Maven, no server, no UI) — maven-plugin.md §3. One entry point
 * shared by the Maven mojo ({@code jsonCasted-maven-plugin}), the CLI ({@link GenCli}) and a future
 * REST facade: resolve project → load the bundle's gen index (own + imports) → load the model
 * descriptor from the bundle main's {@code _woodModel} → validate (ERROR aborts when
 * {@code failOnError}) → {@link GeneratorEngine#generate} → write per level mode: WHOLESALE (M2)
 * into {@code targetRootM2}, MERGE (M1a) into {@code srcRootM1a} through the {@link MergeEngine}
 * (sidecar under {@code sidecarDir}, optional phase-2 {@link MergeAgent} when
 * {@code agentMerge=true}) → combined {@link GenRunReport}.
 *
 * @author Janusch Rentenatus
 */
public final class GenService {

    private static final Logger LOGGER = Logger.getLogger(GenService.class.getName());

    /** Options of one {@link #runGen} call. */
    public record GenOptions(Path bundleDir, File projectRoot, File targetRootM2, File srcRootM1a,
                             File sidecarDir, String encoding, boolean failOnError, boolean agentMerge,
                             MergeAgent mergeAgent, String modelFileName,
                             Map<String, String> generatorKeyOverrides, Set<String> onlyKeys) {

        /** Legacy 9-arg constructor: no model/key overrides (descriptor's own binding applies). */
        public GenOptions(Path bundleDir, File projectRoot, File targetRootM2, File srcRootM1a,
                          File sidecarDir, String encoding, boolean failOnError, boolean agentMerge,
                          MergeAgent mergeAgent) {
            this(bundleDir, projectRoot, targetRootM2, srcRootM1a, sidecarDir, encoding,
                    failOnError, agentMerge, mergeAgent, null, null, null);
        }

        /** Defaults per maven-plugin.md §5: everything below the bundle dir. */
        public static GenOptions defaults(Path bundleDir) {
            final File b = bundleDir.toFile();
            return new GenOptions(bundleDir, b,
                    new File(b, "target/generated-sources/jsoncasted"),
                    new File(b, "src/main/java"),
                    new File(b, ".gen"),
                    "UTF-8", true, false, null);
        }

        /**
         * Applies a persisted {@link GenRunProfile} (`.woodbundle.json` → {@code genRuns[]}) on top of
         * these options: {@code model} overrides the model file, {@code keys} the descriptor's
         * generators map (entry-wise), {@code onlyKeys} restricts the run, {@code agentMerge} the flag.
         */
        public GenOptions withProfile(de.jare.jsoncasted.project.GenRunProfile p) {
            if (p == null) {
                return this;
            }
            Map<String, String> keys = generatorKeyOverrides;
            final Map<String, String> profileKeys = p.keysAsMap();
            if (!profileKeys.isEmpty()) {
                keys = new LinkedHashMap<>(profileKeys);
                if (generatorKeyOverrides != null) {
                    keys.putAll(generatorKeyOverrides); // explicit call-site overrides win
                }
            }
            final Set<String> only = p.getOnlyKeys() == null || p.getOnlyKeys().isEmpty()
                    ? onlyKeys
                    : new LinkedHashSet<>(p.getOnlyKeys());
            return new GenOptions(bundleDir, projectRoot, targetRootM2, srcRootM1a, sidecarDir, encoding,
                    failOnError, p.getAgentMerge() != null ? p.getAgentMerge() : agentMerge,
                    mergeAgent,
                    p.getModel() != null && !p.getModel().isBlank() ? p.getModel() : modelFileName,
                    keys, only);
        }
    }

    private GenService() {
    }

    /**
     * Runs one generation pass over the bundle and returns the combined run report (never null).
     *
     * @throws GenException on validation ERROR (when failOnError), unknown generator keys, missing
     *                      {@code _woodModel}, or unreadable descriptor
     */
    public static GenRunReport runGen(GenOptions o) throws Exception {
        Objects.requireNonNull(o, "options");
        final Path bundleDir = o.bundleDir().toAbsolutePath().normalize();
        final BundleResolver resolver = new BundleImportResolver().forProject(o.projectRoot());
        final GeneratorSets.GenIndex index = GeneratorSets.loadForBundle(bundleDir, resolver);
        for (String w : index.warnings()) {
            LOGGER.warning("gen import warning: " + w);
        }
        final String mainName = new de.jare.jsoncasted.project.ProjectFileService()
                .loadBundleDescriptor(bundleDir.toFile()).getMain();
        final JsonBundle bundle = JsonBundle.open(new File(bundleDir.toFile(), mainName),
                resolver, JsonDebugLevel.SIMPLE);
        String modelPath = o.modelFileName();
        if (modelPath == null || modelPath.isBlank()) {
            modelPath = de.jare.jsoncasted.io.convertservice.WoodElementResolver
                    .extractDescriptionFilePath(bundle.getMainResource());
        }
        if (modelPath == null || modelPath.isBlank()) {
            throw new GenException("bundle main " + bundleDir + " has no _woodModel.fileName entry"
                    + " and no modelFileName override given");
        }
        final Path descFile = bundleDir.resolve(modelPath).normalize();
        if (!java.nio.file.Files.isRegularFile(descFile)) {
            throw new GenException("model descriptor file not found in bundle " + bundleDir + ": " + modelPath);
        }
        final JsonModelDescriptor descriptor = JsonModelDescriptorReader.read(descFile);

        final DescriptorValidationRunner runner = new DescriptorValidationRunner();
        runner.addContributor(new CoreDescriptorValidatorContributor());
        final ValidationResult<?> vr = runner.validate(descriptor);
        if (vr.hasErrors()) {
            final String msg = vr.getDiagnostics().toString();
            if (o.failOnError()) {
                throw new GenException("model descriptor validation failed (" + descFile + "): " + msg);
            }
            LOGGER.warning("descriptor validation errors (ignored, failOnError=false): " + msg);
        }

        final GeneratorEngine engine = new GeneratorEngine();
        final List<GenArtifact> artifacts = engine.generate(descriptor, index,
                o.generatorKeyOverrides(), o.onlyKeys());
        final List<GenArtifact> m2 = new ArrayList<>();
        final List<GenArtifact> m1a = new ArrayList<>();
        for (GenArtifact a : artifacts) {
            (a.getMode() == OverwriteMode.MERGE ? m1a : m2).add(a);
        }
        final GenRunReport report = new GenRunReport();
        if (!m2.isEmpty()) {
            final GenRunReport r = engine.write(m2, o.targetRootM2(), o.encoding(), OverwriteMode.WHOLESALE);
            for (GenRunReport.FileReport f : r.getFiles()) {
                report.add(f);
            }
        }
        if (!m1a.isEmpty()) {
            final Charset cs = Charset.forName(o.encoding() == null || o.encoding().isBlank()
                    ? "UTF-8" : o.encoding());
            final GenRunReport r = MergeEngine.merge(m1a, o.srcRootM1a(), o.sidecarDir(), cs,
                    o.agentMerge(), o.mergeAgent());
            for (GenRunReport.FileReport f : r.getFiles()) {
                report.add(f);
            }
        }
        return report;
    }

    /**
     * Runs a persisted {@link de.jare.jsoncasted.project.GenRunProfile} (`.woodbundle.json` →
     * {@code genRuns[]}, matched by name) on top of the given base options — the repeatable,
     * bundle-declared variant of {@link #runGen}.
     *
     * @throws GenException when no profile with that name exists in the bundle descriptor
     */
    public static GenRunReport runGenProfile(GenOptions base, String profileName) throws Exception {
        Objects.requireNonNull(base, "base");
        final de.jare.jsoncasted.project.BundleDescriptor bd = new de.jare.jsoncasted.project.ProjectFileService()
                .loadBundleDescriptor(base.bundleDir().toFile());
        final de.jare.jsoncasted.project.GenRunProfile p = bd.genRun(profileName);
        if (p == null) {
            throw new GenException("no genRuns profile '" + profileName + "' in "
                    + new File(base.bundleDir().toFile(), ".woodbundle.json")
                    + " — declared: " + bd.getGenRuns().stream().map(G -> G.getName()).toList());
        }
        return runGen(base.withProfile(p));
    }
}
