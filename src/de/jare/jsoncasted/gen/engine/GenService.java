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
import java.util.List;
import java.util.Objects;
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
                             MergeAgent mergeAgent) {

        /** Defaults per maven-plugin.md §5: everything below the bundle dir. */
        public static GenOptions defaults(Path bundleDir) {
            final File b = bundleDir.toFile();
            return new GenOptions(bundleDir, b,
                    new File(b, "target/generated-sources/jsoncasted"),
                    new File(b, "src/main/java"),
                    new File(b, ".gen"),
                    "UTF-8", true, false, null);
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
        final String modelPath = de.jare.jsoncasted.io.convertservice.WoodElementResolver
                .extractDescriptionFilePath(bundle.getMainResource());
        if (modelPath == null || modelPath.isBlank()) {
            throw new GenException("bundle main " + bundleDir + " has no _woodModel.fileName entry");
        }
        final Path descFile = bundleDir.resolve(modelPath).normalize();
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
        final List<GenArtifact> artifacts = engine.generate(descriptor, index);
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
}
