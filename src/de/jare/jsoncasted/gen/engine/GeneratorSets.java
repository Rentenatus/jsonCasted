/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.gen.GeneratorSet;
import de.jare.jsoncasted.gen.GeneratorSetDefinition;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Resolves generator keys to {@link GeneratorSet} documents (generation-levels.md §2): a key is the
 * {@code GeneratorSet.name} <em>inside</em> the document, never its file name. Generator documents live
 * in the bundle's {@code gen} partition (or an imported generator bundle via {@code _woodLink}); this
 * class indexes them by name and fails loudly on unknown or duplicate keys.
 */
public final class GeneratorSets {

    private GeneratorSets() {
    }

    /** Indexes the given sets by their {@link GeneratorSet#getName() name}; duplicate names → GenException. */
    public static Map<String, GeneratorSet> indexByName(Collection<GeneratorSet> sets) {
        final Map<String, GeneratorSet> byName = new LinkedHashMap<>();
        for (GeneratorSet set : sets) {
            final String name = set.getName();
            if (name == null || name.isBlank()) {
                throw new GenException("generator document without name (name is the resolution key): " + set);
            }
            final GeneratorSet prev = byName.putIfAbsent(name, set);
            if (prev != null && prev != set) {
                throw new GenException("duplicate generator key '" + name + "' in bundle gen partition");
            }
        }
        return byName;
    }

    /** Resolves a key to its set, or null when absent. */
    public static GeneratorSet resolve(Map<String, GeneratorSet> byName, String key) {
        return key == null ? null : byName.get(key);
    }

    /** Resolves a key or throws — the validator rule "generators key must resolve in the bundle". */
    public static GeneratorSet require(Map<String, GeneratorSet> byName, String key) {
        final GeneratorSet set = resolve(byName, key);
        if (set == null) {
            throw new GenException("unknown generator key '" + key + "' — not found in the bundle's gen"
                    + " partition (keys are GeneratorSet names, not file names). Known: " + byName.keySet());
        }
        return set;
    }

    /**
     * Loads all {@code *.json} files of a directory (the gen partition) as generator sets and indexes
     * them by name. Files that do not parse as a GeneratorSet root are skipped with a marker in the
     * returned list? No — they fail: a non-generator file in the gen partition is a configuration error.
     */
    public static Map<String, GeneratorSet> loadFromDir(Path genDir) {
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final List<GeneratorSet> sets = new ArrayList<>();
        if (genDir == null || !Files.isDirectory(genDir)) {
            return indexByName(sets);
        }
        try (Stream<Path> files = Files.list(genDir)) {
            for (Path f : files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                sets.add(loadOne(f, def));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read gen partition " + genDir, e);
        }
        return indexByName(sets);
    }

    private static GeneratorSet loadOne(Path f, GeneratorSetDefinition def) {
        try {
            final String json = Files.readString(f);
            final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
            final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(),
                    def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
            return (GeneratorSet) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());
        } catch (Exception e) {
            throw new GenException("cannot load generator document " + f
                    + " — every *.json in the gen partition must parse as a GeneratorSet", e);
        }
    }
}
