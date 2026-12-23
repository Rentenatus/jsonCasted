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
import de.jare.jsoncasted.gen.TemplateNode;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonNode;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.project.BundleDescriptor;
import de.jare.jsoncasted.project.BundleImport;
import de.jare.jsoncasted.project.BundleImportResolver;
import de.jare.jsoncasted.project.BundleResolver;
import de.jare.jsoncasted.project.ProjectFileService;
import de.jare.jsoncasted.project.ResolvedBundle;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Resolves generator keys to {@link GeneratorSet} documents (generation-levels.md §2,
 * generator-as-model.md §4): a key is the {@link GeneratorSet#getName() name} <em>inside</em> the
 * document, never its file name. Generator documents live in a bundle's {@code gen} partition; the
 * sets of <em>imported</em> bundles (`.woodbundle.json` {@code imports}, resolved through the
 * project's {@link BundleResolver}) join the index with lower priority — the own bundle's document
 * with the same name wins (override, generator-as-model.md §4). Additionally every template fragment
 * (a {@link TemplateNode} carrying a {@code _woodObjectId}) is registered under {@code self::id},
 * {@code <bundleName>::id} and {@code <fileBase>::id}, so a {@code RefNode} link can point into an
 * imported generator bundle ({@code "baseBundle::42"}).
 */
public final class GeneratorSets {

    /**
     * The loaded gen partitions of a bundle and its imports: generator sets by name, template
     * fragments by wood link, and non-fatal load warnings (unresolved imports, overridden or
     * shadowed generator names).
     */
    public record GenIndex(Map<String, GeneratorSet> setsByName, Map<String, TemplateNode> fragments,
            List<String> warnings) {

        /** Resolves a key or throws — the rule "generators key must resolve in the bundle or its imports". */
        public GeneratorSet require(String key) {
            return GeneratorSets.require(setsByName, key);
        }
    }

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
        if (key == null) {
            // a generators map exists but assigns no key to this level repo, and the resolver has no
            // default for the null key (resolve() maps null to null by design)
            throw new GenException("no generator key assigned for this level repo and no default generator"
                    + " set for the null key. Known keys: " + byName.keySet());
        }
        final GeneratorSet set = resolve(byName, key);
        if (set == null) {
            throw new GenException("unknown generator key '" + key + "' — not found in the bundle's gen"
                    + " partition or its imports (keys are GeneratorSet names, not file names). Known: "
                    + byName.keySet());
        }
        return set;
    }

    /**
     * Loads all {@code *.json} files of a directory (one gen partition) as generator sets and indexes
     * them by name. Files that do not parse as a GeneratorSet root fail loudly: a non-generator file
     * in the gen partition is a configuration error.
     */
    public static Map<String, GeneratorSet> loadFromDir(Path genDir) {
        return loadFromDir(genDir, null).setsByName();
    }

    /**
     * Loads one gen partition directory. {@code namespace} (the bundle name) additionally registers
     * every template fragment under {@code <namespace>::id} besides {@code self::id} and
     * {@code <fileBase>::id}.
     */
    public static GenIndex loadFromDir(Path genDir, String namespace) {
        final Map<String, GeneratorSet> byName = new LinkedHashMap<>();
        final Map<String, TemplateNode> fragments = new LinkedHashMap<>();
        final List<String> warnings = new ArrayList<>();
        loadDirInto(genDir, namespace, byName, fragments, true, warnings, "gen partition " + genDir);
        return new GenIndex(byName, fragments, warnings);
    }

    /**
     * Loads a SINGLE generator document (one {@code .json} file with one named GeneratorSet) into a
     * GenIndex — the facade case "one model + one generator json -> artifacts". The set is registered
     * under its {@code name} (the resolution key) and its fragments under {@code self::id} /
     * {@code <namespace>::id} / {@code <fileBase>::id}, exactly like a one-file gen partition.
     */
    public static GenIndex loadFile(Path genFile, String namespace) {
        if (genFile == null || !Files.isRegularFile(genFile)) {
            throw new GenException("not a generator file: " + genFile);
        }
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final LoadedGen loaded = loadOne(genFile, def);
        final String name = loaded.set().getName();
        if (name == null || name.isBlank()) {
            throw new GenException("generator document without name (name is the resolution key): " + genFile);
        }
        final Map<String, GeneratorSet> byName = new LinkedHashMap<>();
        byName.put(name, loaded.set());
        final Map<String, TemplateNode> fragments = new LinkedHashMap<>();
        final String fileBase = genFile.getFileName().toString().replaceAll("\\.json$", "");
        collectFragments(loaded.rawRoot(), loaded.set(), namespace, fileBase, fragments);
        return new GenIndex(byName, fragments, new ArrayList<>());
    }

    /**
     * Loads the gen partitions of a bundle <em>and its imported bundles</em> (generator-as-model.md
     * §4): the bundle's own {@code .woodbundle.json} {@code imports} are resolved through the given
     * {@link BundleResolver}; each resolved base bundle contributes its {@code gen} partition under
     * its bundle name. The own bundle's documents override imported ones with the same generator
     * name (recorded as a warning). Unresolved imports never block the load — they land in
     * {@link GenIndex#warnings()}, exactly like bundle import wiring (project-imports.md).
     *
     * @param bundleFolder the folder carrying {@code .woodbundle.json}
     * @param resolver the project's resolver, may be null (then only the own gen partition loads)
     */
    public static GenIndex loadForBundle(Path bundleFolder, BundleResolver resolver) {
        final Map<String, GeneratorSet> byName = new LinkedHashMap<>();
        final Map<String, TemplateNode> fragments = new LinkedHashMap<>();
        final List<String> warnings = new ArrayList<>();
        final BundleDescriptor own = readBundleDescriptor(bundleFolder, warnings);
        final String ownName = own != null && own.getName() != null && !own.getName().isBlank()
                ? own.getName() : bundleFolder.getFileName().toString();
        if (own != null && resolver != null) {
            for (BundleImport imp : own.getImports()) {
                if (imp == null || imp.getBundle() == null) {
                    continue;
                }
                final ResolvedBundle rb = resolver.resolve(imp);
                if (rb == null || !rb.isResolved()) {
                    warnings.add("generator import '" + imp.getBundle() + "' unresolved: "
                            + (rb == null ? "resolver returned null" : rb.problem()));
                    continue;
                }
                final Path baseFolder = rb.bundleFolder().toPath();
                final BundleDescriptor base = readBundleDescriptor(baseFolder, warnings);
                // the import's link namespace: key aliases the bundle name (default = name)
                final String defaultName = base != null && base.getName() != null && !base.getName().isBlank()
                        ? base.getName() : imp.getBundle();
                final String baseName = imp.effectiveKey(defaultName);
                loadDirInto(baseFolder.resolve("gen"), baseName, byName, fragments, false, warnings,
                        "imported bundle '" + baseName + "'");
            }
        }
        // own gen partition last: override priority on duplicate generator names
        loadDirInto(bundleFolder.resolve("gen"), ownName, byName, fragments, true, warnings,
                "own bundle '" + ownName + "'");
        return new GenIndex(byName, fragments, warnings);
    }

    private static BundleDescriptor readBundleDescriptor(Path bundleFolder, List<String> warnings) {
        try {
            return new ProjectFileService().loadBundleDescriptor(bundleFolder.toFile());
        } catch (Exception e) {
            warnings.add("cannot read .woodbundle.json of " + bundleFolder + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * Loads every {@code *.json} of one gen partition into the shared maps. When {@code override} is
     * true, an already-present generator name is replaced (own bundle wins over imports, with a
     * warning); otherwise the first (imported) document wins and later duplicates are warned about
     * and skipped.
     */
    private static void loadDirInto(Path genDir, String namespace, Map<String, GeneratorSet> byName,
            Map<String, TemplateNode> fragments, boolean override, List<String> warnings, String source) {
        if (genDir == null || !Files.isDirectory(genDir)) {
            return; // no gen partition is fine (bundle without generators)
        }
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final Set<String> seenInThisDir = Collections.newSetFromMap(new LinkedHashMap<>());
        try (Stream<Path> files = Files.list(genDir)) {
            for (Path f : files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                final LoadedGen loaded = loadOne(f, def);
                final String name = loaded.set().getName();
                if (name == null || name.isBlank()) {
                    throw new GenException("generator document without name (name is the resolution key): " + f);
                }
                if (!seenInThisDir.add(name)) {
                    throw new GenException("duplicate generator key '" + name + "' within one gen partition: " + f);
                }
                final GeneratorSet prev = byName.get(name);
                if (prev != null && prev != loaded.set()) {
                    if (override) {
                        warnings.add("generator '" + name + "' from " + source + " overrides the one from '"
                                + prev.getName() + "' (own bundle wins, generator-as-model.md §4)");
                        byName.put(name, loaded.set());
                    } else {
                        warnings.add("generator '" + name + "' from " + source + " ignored — already provided"
                                + " by an earlier import (first import wins)");
                        continue;
                    }
                } else {
                    byName.put(name, loaded.set());
                }
                final String fileBase = f.getFileName().toString().replaceAll("\\.json$", "");
                collectFragments(loaded.rawRoot(), loaded.set(), namespace, fileBase, fragments);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read gen partition " + genDir, e);
        }
    }

    private record LoadedGen(GeneratorSet set, JsonNode rawRoot) {
    }

    private static LoadedGen loadOne(Path f, GeneratorSetDefinition def) {
        try {
            final String json = Files.readString(f);
            final JsonResource raw = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
            final WoodResolution res = JsonParser.parse(raw, def.getDescriptor(),
                    def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
            return new LoadedGen((GeneratorSet) JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer()),
                    raw.getRoot());
        } catch (Exception e) {
            throw new GenException("cannot load generator document " + f
                    + " — every *.json in a gen partition must parse as a GeneratorSet", e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // fragment index: every _woodDefinitions entry -> standalone-built TemplateNode POJO,
    // registered under self::id / <namespace>::id / <fileBase>::id
    // ---------------------------------------------------------------------------------------------

    /**
     * Builds every {@code _woodDefinitions} entry of the raw document as a standalone
     * {@link TemplateNode} (inner {@code self::} links are resolved recursively against the same
     * definitions; cycles stay dangling and are caught by the engine's ref cycle detection) and
     * registers it under {@code self::id}, {@code <namespace>::id} and {@code <fileBase>::id}, so
     * {@code RefNode} links resolve across documents and bundles. Fragments referenced only through
     * a {@link de.jare.jsoncasted.gen.RefNode#getLink() RefNode.link} string are NOT part of the
     * structurally built object graph — this is why each definition is built standalone instead of
     * walking the built graph.
     */
    private static void collectFragments(JsonNode rawRoot, GeneratorSet set, String namespace, String fileBase,
            Map<String, TemplateNode> out) {
        final GeneratorSetDefinition def = GeneratorSetDefinition.getInstance();
        final Map<String, TemplateNode> memo = new LinkedHashMap<>();
        final Set<String> inProgress = new LinkedHashSet<>();
        final JsonNode defs = rawRoot != null && rawRoot.isObject()
                ? rawRoot.asObjectValues().get(JsonTerms.TERM_WOOD_DEFINITIONS) : null;
        if (defs != null && defs.isArray()) {
            for (JsonNode d : defs.asArray()) {
                registerDef(d, rawRoot, def, namespace, fileBase, out, memo, inProgress);
            }
        }
        // GeneratorSet.imports may point at self:: fragments of the same document as well
        if (set.getImports() != null) {
            for (String link : set.getImports()) {
                if (link != null && link.startsWith(JsonTerms.PREFIX_SELF)) {
                    final JsonNode d = findDefinition(rawRoot, link.substring(JsonTerms.PREFIX_SELF.length()));
                    if (d != null) {
                        registerDef(d, rawRoot, def, namespace, fileBase, out, memo, inProgress);
                    }
                }
            }
        }
    }

    private static void registerDef(JsonNode defNode, JsonNode rawRoot, GeneratorSetDefinition def,
            String namespace, String fileBase, Map<String, TemplateNode> out,
            Map<String, TemplateNode> memo, Set<String> inProgress) {
        if (defNode == null || !defNode.isObject()) {
            return;
        }
        final String id = textOf(defNode.asObjectValues().get(JsonTerms.TERM_WOOD_OBJECT_ID));
        if (id == null) {
            return;
        }
        if (memo.containsKey(id)) {
            registerKeys(id, memo.get(id), namespace, fileBase, out);
            return;
        }
        if (!inProgress.add(id)) {
            return; // cycle — leave dangling, the engine detects ref cycles at runtime
        }
        try {
            final JsonNode resolved = resolveLinks(deepCopy(defNode), rawRoot, inProgress);
            final JsonNode classNode = resolved.asObjectValues().get(JsonTerms.TERM_CLASS);
            final String className = textOf(classNode);
            if (className == null) {
                return;
            }
            final WoodResolution res = JsonParser.parse(resolved.toString(), def.getDescriptor(), className,
                    JsonDebugLevel.SIMPLE);
            final Object pojo = JsonBuilder.buildInstance(def.getModel(), false, res.getAnswer());
            if (pojo instanceof TemplateNode tn) {
                memo.put(id, tn);
                registerKeys(id, tn, namespace, fileBase, out);
            }
        } catch (Exception e) {
            throw new GenException("cannot build generator fragment self::" + id + " of a gen document", e);
        } finally {
            inProgress.remove(id);
        }
    }

    private static void registerKeys(String id, TemplateNode tn, String namespace, String fileBase,
            Map<String, TemplateNode> out) {
        out.put(JsonTerms.PREFIX_SELF + id, tn);
        if (namespace != null && !namespace.isBlank()) {
            out.put(namespace + JsonTerms.COLONCOLON + id, tn);
        }
        if (fileBase != null && !fileBase.isBlank()) {
            out.put(fileBase + JsonTerms.COLONCOLON + id, tn);
        }
    }

    /** Deep copy of a raw node via its JSON serialization ({@link JsonNode#toString()} is JSON). */
    private static JsonNode deepCopy(JsonNode node) {
        try {
            return JsonParserService.parse(node.toString(), JsonDebugLevel.SIMPLE).getRoot();
        } catch (Exception e) {
            throw new GenException("cannot copy generator definition node", e);
        }
    }

    /** Substitutes every {@code _woodLink: "self::M"} in the copy by the (recursively resolved) definition M. */
    private static JsonNode resolveLinks(JsonNode node, JsonNode rawRoot, Set<String> inProgress) {
        if (node.isArray()) {
            final JsonNode copy = JsonNode.arrayNode();
            for (JsonNode item : node.asArray()) {
                copy.add(resolveLinks(item, rawRoot, inProgress));
            }
            return copy;
        }
        if (!node.isObject()) {
            return node;
        }
        final Map<String, JsonNode> values = node.asObjectValues();
        final JsonNode link = values.get(JsonTerms.TERM_WOOD_LINK);
        if (link != null) {
            final String linkStr = textOf(link);
            if (linkStr != null && linkStr.startsWith(JsonTerms.PREFIX_SELF)) {
                final String targetId = linkStr.substring(JsonTerms.PREFIX_SELF.length());
                final JsonNode target = findDefinition(rawRoot, targetId);
                if (target != null && !inProgress.contains(targetId)) {
                    return resolveLinks(deepCopy(target), rawRoot, inProgress);
                }
                // cycle or missing target: leave the dangling link node as-is
            }
            return deepCopy(node);
        }
        final JsonNode copy = JsonNode.objectNode();
        for (Map.Entry<String, JsonNode> e : values.entrySet()) {
            copy.put(e.getKey(), resolveLinks(e.getValue(), rawRoot, inProgress));
        }
        return copy;
    }

    private static JsonNode findDefinition(JsonNode rawRoot, String id) {
        final JsonNode defs = rawRoot == null || !rawRoot.isObject() ? null
                : rawRoot.asObjectValues().get(JsonTerms.TERM_WOOD_DEFINITIONS);
        if (defs == null || !defs.isArray()) {
            return null;
        }
        for (JsonNode def : defs.asArray()) {
            final JsonNode idNode = def.isObject() ? def.asObjectValues().get(JsonTerms.TERM_WOOD_OBJECT_ID) : null;
            if (idNode != null && id.equals(textOf(idNode))) {
                return def;
            }
        }
        return null;
    }

    /** Scalar text of a raw node; {@code _woodObjectId} is a NUMBER, where {@code asText()} is null. */
    private static String textOf(JsonNode node) {
        if (node == null) {
            return null;
        }
        try {
            return node.toText();
        } catch (Exception e) {
            return null;
        }
    }
}
