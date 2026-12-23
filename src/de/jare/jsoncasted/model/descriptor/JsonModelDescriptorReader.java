/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationRunner;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * jc-side read rail for model description files ({@code *_model.json}): loads a file into a fully wired
 * {@link JsonModelDescriptor} — model-bound, via {@link JsonModelDescriptorDefinition} (the descriptor
 * meta-model), NOT by manual deserialization. Same pipeline as jce
 * {@code JsonTreeConverter.loadDescriptor} and {@code gen.engine.GeneratorSets.loadOne}:
 * parse → resolve/build against the descriptor definition → normalize repo tree → adopt annotation
 * values → run the default descriptor validator → two-way sync repo tree ↔ flat map.
 *
 * @author Janusch Rentenatus
 */
public final class JsonModelDescriptorReader {

    private JsonModelDescriptorReader() {
    }

    /**
     * Reads a model description file ({@code *_model.json}) into a {@link JsonModelDescriptor}.
     *
     * @param file the description file, not null
     * @return the loaded, normalized and validated descriptor (validation result travels on
     *         {@link JsonModelDescriptor#getLastValidation()})
     * @throws Exception on IO/parse/build failure
     */
    public static JsonModelDescriptor read(Path file) throws Exception {
        final String json = Files.readString(file);
        return readJson(json, file.toString());
    }

    /**
     * Reads a model description from a JSON string (same pipeline as {@link #read(Path)}, with a label
     * for error messages).
     */
    public static JsonModelDescriptor readJson(String json, String sourceLabel) throws Exception {
        final JsonModelDescriptorDefinition definition = JsonModelDescriptorDefinition.getInstance();
        final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution resolution = JsonParser.parse(raw, definition.getDescriptor(),
                definition.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor descriptor =
                (JsonModelDescriptor) JsonBuilder.buildInstance(definition.getModel(), false, resolution.getAnswer());
        return postProcess(descriptor, raw, sourceLabel);
    }

    /** The load-rail post-processing shared by all readers: repo tree, annotations, validation, map sync. */
    public static JsonModelDescriptor postProcess(JsonModelDescriptor descriptor, JsonResource raw, String sourceLabel) {
        descriptor.normalizeRepoTree(); // package-tree.md C5: merge repo trees into the flat map / build them for legacy flat files
        descriptor.adoptAnnotationValues(raw.getRoot());
        // validation.md §4 Lane C: default descriptor validator (core rules) on every loaded description
        descriptor.setLastValidation(new DescriptorValidationRunner().validate(descriptor));
        // two-way sync AFTER validation: hand-edited files may carry types only in the flat map or only
        // in the repo tree — both directions are merged so consumers see every type
        descriptor.syncRepoTreeWithMap();
        return descriptor;
    }
}
