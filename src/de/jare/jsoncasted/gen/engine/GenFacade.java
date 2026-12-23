/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.OverwriteMode;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptorReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Thin facade for the special case "one model + one generator json → artifacts" (no writer suite of
 * its own — {@link GeneratorEngine} already writes files, WHOLESALE or MERGE). The four steps:
 * <ol>
 * <li>read the model description file model-bound into a {@link JsonModelDescriptor}
 *     ({@link JsonModelDescriptorReader} — meta-model level only, M1b stays a modeling, no domain
 *     builder step),</li>
 * <li>load the generator document(s) into a {@link GeneratorSets.GenIndex}
 *     ({@link GeneratorSets#loadFile} for a single file, {@link GeneratorSets#loadFromDir} for a
 *     gen partition),</li>
 * <li>{@link GeneratorEngine#generate(JsonModelDescriptor, GeneratorSets.GenIndex)} → artifacts,</li>
 * <li>{@link GeneratorEngine#write(List, java.io.File, String, OverwriteMode)} → files + run report.</li>
 * </ol>
 *
 * @author Janusch Rentenatus
 */
public final class GenFacade {

    private GenFacade() {
    }

    /**
     * Steps 1–3 without writing: model.json + generator file/dir → artifacts.
     *
     * @param modelJson the {@code *_model.json} description file
     * @param genFileOrDir a single generator {@code .json} document OR a gen partition directory
     * @return the generated artifacts (mode already set per level repo)
     */
    public static List<GenArtifact> generate(Path modelJson, Path genFileOrDir) throws Exception {
        final JsonModelDescriptor descriptor = JsonModelDescriptorReader.read(modelJson);
        final GeneratorSets.GenIndex index = Files.isDirectory(genFileOrDir)
                ? GeneratorSets.loadFromDir(genFileOrDir, null)
                : GeneratorSets.loadFile(genFileOrDir, null);
        // facade fallback: a model without a generators map + exactly one generator document
        // -> that single set is the default for every level repo
        final java.util.function.Function<String, de.jare.jsoncasted.gen.GeneratorSet> resolver;
        if (descriptor.getGenerators() == null || descriptor.getGenerators().isEmpty()) {
            if (index.setsByName().size() == 1) {
                final de.jare.jsoncasted.gen.GeneratorSet only = index.setsByName().values().iterator().next();
                resolver = k -> only;
            } else {
                resolver = index::require;
            }
        } else {
            resolver = index::require;
        }
        return new GeneratorEngine().generate(descriptor, resolver);
    }

    /**
     * Steps 1–4: generate and write into {@code targetRoot}.
     *
     * @param mode WHOLESALE (M2 default) or MERGE (M1a, sidecar + lite-parser 3-way merge)
     * @return the run report (per-file status OK/OK_ADDITIVE/CREATED/ERROR + conflicts)
     */
    public static GenRunReport run(Path modelJson, Path genFileOrDir, Path targetRoot, OverwriteMode mode)
            throws Exception {
        final List<GenArtifact> artifacts = generate(modelJson, genFileOrDir);
        return new GeneratorEngine().write(artifacts, targetRoot.toFile(), "UTF-8", mode);
    }

    /** Convenience: WHOLESALE write (the M2 case "one model → one Definition.java"). */
    public static GenRunReport run(Path modelJson, Path genFileOrDir, Path targetRoot) throws Exception {
        return run(modelJson, genFileOrDir, targetRoot, OverwriteMode.WHOLESALE);
    }
}
