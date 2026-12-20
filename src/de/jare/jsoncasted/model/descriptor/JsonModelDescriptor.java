/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParseException;
import de.jare.jsoncasted.io.JsonWriteException;
import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.lang.JsonNode;
import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.model.JsonRepo;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import de.jare.jsoncasted.validation.core.ValidationResult;
import de.jare.jsoncasted.validation.descriptor.DescriptorValidationDiagnostic;
import java.util.HashMap;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Description of a complete JsonModel.
 *
 * <p>
 * This class serves as the registry of all described types in a model. It provides methods for adding, looking up, and
 * managing type descriptors, as well as validation of the complete model structure.</p>
 *
 * <p>
 * Key features:</p>
 * <ul>
 * <li>Type registration and lookup by name</li>
 * <li>Support for perceptual type matching (handling simple vs. qualified names)</li>
 * <li>Validation of type consistency</li>
 * <li>Unmodifiable views of all registered types</li>
 * <li>Repository descriptor registry for external resource models</li>
 * </ul>
 *
 * @author Janusch Rentenatus
 */
public class JsonModelDescriptor {

    /**
     * Deep-clones a type of the source model into this descriptor (recursively, cycle-safe via the cache) and
     * registers the clone. Field types that are not present yet are cloned along (transitive closure).
     */
    // -------------------------------------------------------------------------
    // Clone-at-Import (dependent-models.md §11): import the PUBLIC types of another model as deep clones
    // -------------------------------------------------------------------------
    /**
     * Imports the PUBLIC types of another model as deep clones (Clone-at-Import, dependent-models.md §11):
     * every own PUBLIC type of {@code other} plus the transitive closure of its field types is cloned into this
     * descriptor. Clones of types that were PUBLIC in the other model get origin {@link JsonTypeOrigin#EXTERNAL},
     * closure types that were PROTECTED there get {@link JsonTypeOrigin#DEEP_EXTERNAL}. Own types of this model
     * are never overwritten (shadowing), and clones of the other model are not re-exported (only OWN entries are
     * imported). After the import this descriptor is self-contained - the other model is not needed at runtime.
     *
     * @param other the model whose PUBLIC types are imported
     * @return the number of directly imported (EXTERNAL) types
     */
    private final String modelName;
    private final JsonInstance<JsonTypeDescriptor> describedTypes = new JsonInstance<>();
    private final JsonInstance<JsonModelDescriptor> repoDescriptors = new JsonInstance<>();

    /**
     * Model references this model imports PUBLIC types from (dependent-models.md §4). {@code null} until the
     * first import - with skippingNulls an unused imports list is not written into description files.
     */
    private List<String> imports;

    private JsonDefinitionsDescriptor definitionsRoot;
    private boolean withSelfDescription;
    private String rootNodeCast;
    /**
     * Persisted package tree (package-tree.md, variant C4): own modeled types grouped into nested
     * {@link JsonRepo} nodes by package segment; the root repo may have {@code repoName = ""} (default
     * package). Basic/primitive and EXTERNAL/DEEP_EXTERNAL types are never placed in the tree - they stay
     * in the flat {@link #describedTypes} map. {@code null} until {@code describe()} builds it; skipped on
     * write when null (withSkippingNulls).
     */
    private JsonRepo rootRepo;
    /**
     * Persisted package trees (package-tree.md C5): four repos, 1:1 with the level maps —
     * {@code classesRepo}/{@code interfacesRepo} (M2, generated OVERWRITE) and
     * {@code enumsRepo}/{@code strategiesRepo} (M1a, generated MERGE, generation-levels.md §2).
     * The level is structural: a leaf's repo decides its level — no leaf annotation. Legacy files
     * with a single {@link #rootRepo} are split on load by {@link #normalizeRepoTree()}.
     * {@code null} until {@code describe()} builds them; skipped on write when null.
     */
    private JsonRepo classesRepo;
    private JsonRepo interfacesRepo;
    private JsonRepo enumsRepo;
    private JsonRepo strategiesRepo;
    private transient volatile Map<String, List<JsonFieldDescriptor>> fieldMap;
    private transient volatile Map<String, List<JsonTypeDescriptor>> typesByField;
    // Lane C result of the last DescriptorValidationRunner run over this descriptor (validation.md §4);
    // transient, never serialized - set by the load rail (jce JsonTreeConverter.loadDescriptor)
    private transient volatile ValidationResult<DescriptorValidationDiagnostic> lastValidation;

    /**
     * Constructs a model descriptor with the specified model name.
     *
     * @param modelName the name of the model (must not be null).
     */
    public JsonModelDescriptor(String modelName) {
        this.modelName = Objects.requireNonNull(modelName, "modelName");
    }

    // -------------------------------------------------------------------------
    // Base data
    // -------------------------------------------------------------------------
    /**
     * Returns the model name.
     *
     * @return the model name.
     */
    public String getModelName() {
        return modelName;
    }

    public boolean isWithSelfDescription() {
        return withSelfDescription;
    }

    public void withSelfDescription(boolean withSelfDescription) {
        this.withSelfDescription = withSelfDescription;
    }

    public String getRootNodeCast() {
        return rootNodeCast;
    }

    public void setRootNodeCast(String rootNodeCast) {
        this.rootNodeCast = rootNodeCast;
    }

    /**
     * Returns the persisted package tree (package-tree.md, C4), or {@code null} if none was built/loaded.
     *
     * @return the root repo of the package tree.
     */
    public JsonRepo getRootRepo() {
        return rootRepo;
    }

    public void setRootRepo(JsonRepo rootRepo) {
        this.rootRepo = rootRepo;
    }

    public JsonRepo getClassesRepo() {
        return classesRepo;
    }

    public void setClassesRepo(JsonRepo classesRepo) {
        this.classesRepo = classesRepo;
    }

    public JsonRepo getInterfacesRepo() {
        return interfacesRepo;
    }

    public void setInterfacesRepo(JsonRepo interfacesRepo) {
        this.interfacesRepo = interfacesRepo;
    }

    public JsonRepo getEnumsRepo() {
        return enumsRepo;
    }

    public void setEnumsRepo(JsonRepo enumsRepo) {
        this.enumsRepo = enumsRepo;
    }

    public JsonRepo getStrategiesRepo() {
        return strategiesRepo;
    }

    public void setStrategiesRepo(JsonRepo strategiesRepo) {
        this.strategiesRepo = strategiesRepo;
    }

    /**
     * Returns all persisted repo roots (C5: the four level repos; a legacy {@link #rootRepo} counts
     * as classes when the four are not set), never null entries.
     */
    public List<JsonRepo> getAllRepos() {
        final List<JsonRepo> repos = new ArrayList<>();
        if (classesRepo != null) {
            repos.add(classesRepo);
        }
        if (interfacesRepo != null) {
            repos.add(interfacesRepo);
        }
        if (enumsRepo != null) {
            repos.add(enumsRepo);
        }
        if (strategiesRepo != null) {
            repos.add(strategiesRepo);
        }
        if (repos.isEmpty() && rootRepo != null) {
            repos.add(rootRepo);
        }
        return repos;
    }

    /**
     * Level classification of a type for the C5 four-repo persisted view (package-tree.md §3.6):
     * strategy marker → strategies, non-empty {@code permittedValues} → enums, non-empty
     * {@code implementors} (interface) → interfaces, else classes.
     *
     * @return 0 = classes, 1 = interfaces, 2 = enums, 3 = strategies
     */
    public static int repoKindOf(JsonTypeDescriptor type) {
        if (type.isStrategy()) {
            return 3;
        }
        if (type.getPermittedValues() != null && !type.getPermittedValues().isEmpty()) {
            return 2;
        }
        if (!type.getImplementors().isEmpty()) {
            return 1;
        }
        return 0;
    }

    /**
     * True for types that stay in the flat {@code describedTypes} map and never enter a repo tree
     * (package-tree.md §3.3/§3.6): EXTERNAL/DEEP_EXTERNAL clones, the root Object, and basic/primitive
     * types. An own enum (non-empty {@code permittedValues}) is primitive-flagged (nodeType STRING)
     * but still a modeled type — under C5 it belongs into the {@code enumsRepo}, so it does NOT stay
     * in the flat map.
     */
    public static boolean staysInFlatMap(JsonTypeDescriptor type, String typeName) {
        if (JsonTypeOrigin.isExternal(type.getOrigin()) || JsonTerms.ROOT_OBJECT_TYPE.equals(typeName)) {
            return true;
        }
        return type.isPrimitive()
                && (type.getPermittedValues() == null || type.getPermittedValues().isEmpty())
                && !type.isStrategy();
    }

    private JsonRepo repoForKind(int kind) {
        return switch (kind) {
            case 1 -> interfacesRepo;
            case 2 -> enumsRepo;
            case 3 -> strategiesRepo;
            default -> classesRepo;
        };
    }

    private void setRepoForKind(int kind, JsonRepo repo) {
        switch (kind) {
            case 1 -> interfacesRepo = repo;
            case 2 -> enumsRepo = repo;
            case 3 -> strategiesRepo = repo;
            default -> classesRepo = repo;
        }
    }

    /**
     * Returns the result of the last Lane-C validation run over this descriptor
     * (validation.md §4), or {@code null} if it was never validated.
     *
     * @return the last descriptor validation result
     */
    public ValidationResult<DescriptorValidationDiagnostic> getLastValidation() {
        return lastValidation;
    }

    public void setLastValidation(ValidationResult<DescriptorValidationDiagnostic> lastValidation) {
        this.lastValidation = lastValidation;
    }

    /**
     * Flattens the {@link #rootRepo} tree back into the flat {@link #describedTypes} map (read transform,
     * package-tree.md §3.2): every {@link JsonTypeDescriptor} leaf is registered by its type name.
     * Existing map entries win (putIfAbsent), so a complete flat map stays authoritative and the tree is
     * an additional structure.
     */
    public void flattenRootRepoTypes() {
        for (JsonRepo repo : getAllRepos()) {
            flattenRepo(repo);
        }
        if (rootRepo != null) {
            flattenRepo(rootRepo); // legacy single rootRepo, not yet migrated
        }
    }

    private void flattenRepo(JsonRepo repo) {
        if (repo.getContents() != null) {
            for (Object content : repo.getContents()) {
                if (content instanceof JsonTypeDescriptor type) {
                    addType(type);
                }
            }
        }
        if (repo.getSubRepos() != null) {
            for (JsonRepo sub : repo.getSubRepos()) {
                flattenRepo(sub);
            }
        }
    }

    /**
     * Normalizes the descriptor after loading a description file (package-tree.md §3.2, step 2): the tree
     * leaves are flattened into the flat map, and if the file had no tree (legacy flat-map format), the tree
     * is built from the own types of the map. After this call the in-memory invariant holds: the map is
     * complete (persisted non-modeled entries + own types from the tree) and {@link #rootRepo} is set.
     */
    public void normalizeRepoTree() {
        syncRepoTreeWithMap();
    }

    /**
     * Legacy migration (package-tree.md §3.6): a file written with the old single {@link #rootRepo}
     * shape is split into the four C5 repos by leaf classification ({@link #repoKindOf}):
     * {@code permittedValues} → enumsRepo, {@code implementors} → interfacesRepo, else classesRepo
     * (strategies did not exist under C4). Runs whenever {@code rootRepo} is set — also for mixed
     * files that already carry some of the four repos (leaves are merged in, never lost) — and
     * clears {@link #rootRepo} afterwards, so the field is load-only and never persisted again.
     */
    public void migrateLegacyRootRepo() {
        if (rootRepo == null) {
            return;
        }
        for (int kind = 0; kind < 4; kind++) {
            if (repoForKind(kind) == null) {
                setRepoForKind(kind, new JsonRepo(""));
            }
        }
        splitRepoIntoKinds(rootRepo);
        rootRepo = null;
    }

    private void splitRepoIntoKinds(JsonRepo legacyRoot) {
        // collect (type, packagePath) with the full path incl. the (possibly collapsed) root name
        final List<JsonTypeDescriptor> leaves = new ArrayList<>();
        final List<String> paths = new ArrayList<>();
        final String rootName = legacyRoot.getRepoName() == null ? "" : legacyRoot.getRepoName();
        collectLegacyLeaves(legacyRoot, rootName, leaves, paths);
        for (int i = 0; i < leaves.size(); i++) {
            final JsonTypeDescriptor type = leaves.get(i);
            final JsonRepo target = repoForKind(repoKindOf(type));
            JsonRepo node = target;
            final String pkg = paths.get(i);
            if (pkg != null && !pkg.isEmpty()) {
                for (String segment : pkg.split("\\.")) {
                    node = childRepo(node, segment);
                }
            }
            node.getContents().add(type);
        }
        for (int kind = 0; kind < 4; kind++) {
            final JsonRepo root = repoForKind(kind);
            if (root != null) {
                collapseCommonPrefixIntoRoot(root);
            }
        }
    }

    private static void collectLegacyLeaves(JsonRepo repo, String path, List<JsonTypeDescriptor> leaves,
            List<String> paths) {
        if (repo.getContents() != null) {
            for (Object content : repo.getContents()) {
                if (content instanceof JsonTypeDescriptor type) {
                    leaves.add(type);
                    paths.add(path);
                }
            }
        }
        if (repo.getSubRepos() != null) {
            for (JsonRepo sub : repo.getSubRepos()) {
                final String childPath = path == null || path.isEmpty() ? sub.getRepoName()
                        : path + "." + sub.getRepoName();
                collectLegacyLeaves(sub, childPath, leaves, paths);
            }
        }
    }

    /**
     * Two-way sync between the flat {@code describedTypes} map and the {@link #rootRepo} tree after
     * loading a description file (package-tree.md §3.2): tree leaves are flattened into the map, and
     * own modeled types that exist only in the map (hand-edited file, added to the flat map but not
     * the tree) are inserted into the tree at their package path — and vice versa. So after this call
     * map and tree are consistent and EditNodes built for the model tree see every type. The prefix
     * collapse is NOT re-applied here (the persisted shape stays stable); legacy files without a tree
     * get one built from the map.
     */
    public void syncRepoTreeWithMap() {
        migrateLegacyRootRepo(); // mixed/legacy files: rootRepo leaves merge into the four repos first
        flattenRootRepoTypes();
        for (int kind = 0; kind < 4; kind++) {
            if (repoForKind(kind) == null) {
                setRepoForKind(kind, new JsonRepo(""));
            }
        }
        for (String typeName : getTypeNames()) {
            final JsonTypeDescriptor type = getType(typeName);
            if (type == null || staysInFlatMap(type, typeName)) {
                continue; // same classification as buildRepoTrees: basic/primitive/foreign never enter the trees
            }
            if (treeContainsAnyType(typeName)) {
                continue;
            }
            JsonRepo node = repoForKind(repoKindOf(type));
            final int dot = typeName.lastIndexOf('.');
            if (dot > 0) {
                for (String segment : typeName.substring(0, dot).split("\\.")) {
                    node = childRepo(node, segment);
                }
            }
            node.getContents().add(type);
        }
    }

    private boolean treeContainsAnyType(String typeName) {
        for (JsonRepo repo : getAllRepos()) {
            if (treeContainsType(repo, typeName)) {
                return true;
            }
        }
        return false;
    }

    private static boolean treeContainsType(JsonRepo repo, String typeName) {
        if (repo.getContents() != null) {
            for (Object c : repo.getContents()) {
                if (c instanceof JsonTypeDescriptor t && typeName.equals(t.getTypeName())) {
                    return true;
                }
            }
        }
        if (repo.getSubRepos() != null) {
            for (JsonRepo sub : repo.getSubRepos()) {
                if (treeContainsType(sub, typeName)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Builds the package tree (package-tree.md, C4) from the types of this descriptor: every type that is
     * neither primitive/basic nor an EXTERNAL/DEEP_EXTERNAL clone is placed into the nested {@link JsonRepo}
     * structure by the package prefix of its (fully qualified) type name; types without a package land in
     * the root repo ({@code repoName = ""}). The tree leaves reference the same {@link JsonTypeDescriptor}
     * objects as the flat map.
     *
     * @param context the descriptor whose types are grouped
     * @return the root repo of the package tree
     */
    public static JsonRepo buildRepoTree(JsonModelDescriptor context) {
        return buildRepoTree(context, null);
    }

    /**
     * Builds the package tree, optionally with a package resolver (package-tree.md, C4): when a type
     * name has no package of its own (registered under a simple name), the resolver — fed by the
     * builder, i.e. the real Java class behind the JsonClass — supplies the full package, so the tree
     * path matches what the builder resolves at runtime. The type name itself stays untouched (flat
     * map key and link target), only the tree placement uses the resolved package.
     *
     * @param context         the descriptor whose types are grouped
     * @param packageResolver maps a type name to its package ("" = default package); may be null
     * @return the root repo of the package tree
     */
    public static JsonRepo buildRepoTree(JsonModelDescriptor context, java.util.function.Function<String, String> packageResolver) {
        JsonRepo root = new JsonRepo("");
        for (String typeName : context.getTypeNames()) {
            final JsonTypeDescriptor type = context.getType(typeName);
            if (type == null || staysInFlatMap(type, typeName)) {
                continue; // basic/primitive, root Object and foreign clones stay in the flat map (package-tree.md §3.3)
            }
            final int dot = typeName.lastIndexOf('.');
            // an explicit FQN in the type name always wins; the builder-resolved package only
            // applies to types registered under a simple name (no package of their own)
            String pkg = dot > 0 ? typeName.substring(0, dot)
                    : packageResolver == null ? "" : packageResolver.apply(typeName);
            if (pkg == null || pkg.isBlank()) {
                pkg = "";
            }
            JsonRepo node = root;
            if (!pkg.isEmpty()) {
                for (String segment : pkg.split("\\.")) {
                    node = childRepo(node, segment);
                }
            }
            node.getContents().add(type);
        }
        collapseCommonPrefixIntoRoot(root);
        return root;
    }

    /**
     * Builds the four C5 package trees (package-tree.md §3.6) from the types of this descriptor:
     * every type that is neither primitive/basic nor an EXTERNAL/DEEP_EXTERNAL clone is classified
     * by {@link #repoKindOf} into its level repo (classes/interfaces/enums/strategies) and placed
     * into that repo's nested {@link JsonRepo} structure by package prefix, with the same
     * builder-resolved-package rule and per-repo common-prefix collapse as {@link #buildRepoTree}.
     * Sets the four repos on the context; the legacy {@link #rootRepo} is not touched.
     *
     * @param context         the descriptor whose types are grouped
     * @param packageResolver maps a type name to its package ("" = default package); may be null
     */
    public static void buildRepoTrees(JsonModelDescriptor context, java.util.function.Function<String, String> packageResolver) {
        final JsonRepo[] roots = new JsonRepo[]{new JsonRepo(""), new JsonRepo(""), new JsonRepo(""), new JsonRepo("")};
        for (String typeName : context.getTypeNames()) {
            final JsonTypeDescriptor type = context.getType(typeName);
            if (type == null || staysInFlatMap(type, typeName)) {
                continue; // basic/primitive, root Object and foreign clones stay in the flat map
            }
            final int dot = typeName.lastIndexOf('.');
            String pkg = dot > 0 ? typeName.substring(0, dot)
                    : packageResolver == null ? "" : packageResolver.apply(typeName);
            if (pkg == null || pkg.isBlank()) {
                pkg = "";
            }
            JsonRepo node = roots[repoKindOf(type)];
            if (!pkg.isEmpty()) {
                for (String segment : pkg.split("\\.")) {
                    node = childRepo(node, segment);
                }
            }
            node.getContents().add(type);
        }
        for (int kind = 0; kind < 4; kind++) {
            collapseCommonPrefixIntoRoot(roots[kind]);
            switch (kind) {
                case 1 -> context.setInterfacesRepo(roots[kind]);
                case 2 -> context.setEnumsRepo(roots[kind]);
                case 3 -> context.setStrategiesRepo(roots[kind]);
                default -> context.setClassesRepo(roots[kind]);
            }
        }
    }

    /**
     * UX optimization of the package tree: when every own type sits below one common package prefix
     * (e.g. all under {@code de.jare.jsoncasted}) and no type lives in the default package, the prefix
     * chain is collapsed into the root repo's name — the root repo is then named
     * {@code de.jare.jsoncasted} instead of {@code ""}, and wjj shows one meaningful root node.
     * The collapse walks only single-child chains whose node holds no types, so a type directly in a
     * package stops the collapse at that package's parent. Done in place on the root object, so a
     * root wood id stays stable. Package paths derived from the tree must include the root name
     * (see GeneratorEngine.findPackage).
     */
    private static void collapseCommonPrefixIntoRoot(JsonRepo root) {
        JsonRepo node = root;
        final List<String> prefix = new ArrayList<>();
        while (node.getContents().isEmpty() && node.getSubRepos().size() == 1) {
            final JsonRepo only = node.getSubRepos().get(0);
            prefix.add(only.getRepoName());
            node = only;
        }
        if (!prefix.isEmpty()) {
            root.setRepoName(String.join(".", prefix));
            root.setContents(node.getContents());
            root.setSubRepos(node.getSubRepos());
        }
    }

    private static JsonRepo childRepo(JsonRepo parent, String segment) {
        for (JsonRepo sub : parent.getSubRepos()) {
            if (segment.equals(sub.getRepoName())) {
                return sub;
            }
        }
        final JsonRepo created = new JsonRepo(segment);
        parent.getSubRepos().add(created);
        return created;
    }

    /**
     * Returns the persisted view of this descriptor (package-tree.md §3.2, step 2): same model data, but
     * the flat {@code describedTypes} map holds only the non-modeled types (basic/primitive, root Object,
     * EXTERNAL/DEEP_EXTERNAL clones) — own modeled types are persisted only inside the {@link #rootRepo}
     * tree. All write entry points ({@link #saveAs}) write this view, so every type id occurs only once
     * in the file; readers merge the tree back via {@link #normalizeRepoTree()}.
     *
     * @return the write view of this descriptor
     */
    public JsonModelDescriptor persistedView() {
        final JsonModelDescriptor view = new JsonModelDescriptor(modelName);
        view.withSelfDescription(withSelfDescription);
        view.setRootNodeCast(rootNodeCast);
        if (imports != null) {
            view.setImports(new ArrayList<>(imports));
        }
        view.setDefinitionsRoot(definitionsRoot);
        final JsonInstance<JsonTypeDescriptor> persisted = new JsonInstance<>();
        for (Map.Entry<String, JsonTypeDescriptor> e : describedTypes.entrySet()) {
            final JsonTypeDescriptor t = e.getValue();
            if (t == null || staysInFlatMap(t, e.getKey())) {
                persisted.put(e.getKey(), t);
            }
        }
        view.setDescribedTypes(persisted);
        if (repoDescriptors != null) {
            repoDescriptors.forEach(view::addRepoDescriptor);
        }
        // C5: the four level repos are the ONLY persisted shape — rootRepo is load-only (legacy
        // migration in normalizeRepoTree/syncRepoTreeWithMap clears it) and never written again.
        // Empty level repos are skipped, so class-only models don't carry enumsRepo:{} noise.
        migrateLegacyRootRepo();
        if (repoHasTypes(classesRepo)) {
            view.setClassesRepo(classesRepo);
        }
        if (repoHasTypes(interfacesRepo)) {
            view.setInterfacesRepo(interfacesRepo);
        }
        if (repoHasTypes(enumsRepo)) {
            view.setEnumsRepo(enumsRepo);
        }
        if (repoHasTypes(strategiesRepo)) {
            view.setStrategiesRepo(strategiesRepo);
        }
        return view;
    }

    /** True when the repo tree hosts at least one type leaf anywhere below. */
    public static boolean repoHasTypes(JsonRepo repo) {
        if (repo == null) {
            return false;
        }
        if (repo.getContents() != null) {
            for (Object c : repo.getContents()) {
                if (c instanceof JsonTypeDescriptor) {
                    return true;
                }
            }
        }
        if (repo.getSubRepos() != null) {
            for (JsonRepo sub : repo.getSubRepos()) {
                if (repoHasTypes(sub)) {
                    return true;
                }
            }
        }
        return false;
    }

    public JsonDefinitionsDescriptor getDefinitionsRoot() {
        return definitionsRoot;
    }

    public void setDefinitionsRoot(JsonDefinitionsDescriptor definitionsRoot) {
        this.definitionsRoot = definitionsRoot;
    }

    /**
     * Returns the number of described types.
     *
     * @return the type count.
     */
    public int size() {
        return describedTypes.size();
    }

    /**
     * Checks if this model has no described types.
     *
     * @return {@code true} if empty.
     */
    public boolean isEmpty() {
        return describedTypes.isEmpty();
    }

    /**
     * Checks if this model has at least one described type.
     *
     * @return {@code true} if not empty.
     */
    public boolean isNotEmpty() {
        return !describedTypes.isEmpty();
    }

    // -------------------------------------------------------------------------
    // Query / Lookup
    // -------------------------------------------------------------------------
    /**
     * Checks if a type with the specified name is registered.
     *
     * @param typeName the type name to check.
     * @return {@code true} if the type is registered.
     */
    public boolean containsType(String typeName) {
        return typeName != null && describedTypes.containsKey(typeName);
    }

    /**
     * Checks if a type with the specified name is described.
     *
     * @param typeName the type name to check.
     * @return {@code true} if the type is described.
     */
    public boolean isDescribed(String typeName) {
        return containsType(typeName);
    }

    /**
     * Returns the type descriptor for the specified type name.
     *
     * @param typeName the type name to look up.
     * @return the type descriptor, or {@code null} if not found.
     */
    public JsonTypeDescriptor getType(String typeName) {
        if (typeName == null) {
            return null;
        }
        return describedTypes.get(typeName);
    }

    /**
     * Returns the type descriptor for the specified type name with perceptual matching.
     *
     * <p>
     * Perceptual matching attempts to find types even if the name doesn't match exactly, for example by matching simple
     * names against fully qualified names.</p>
     *
     * @param typeName the type name to look up.
     * @return the type descriptor, or {@code null} if not found.
     */
    public JsonTypeDescriptor getTypePerceptive(String typeName) {
        if (typeName == null) {
            return null;
        }
        final JsonTypeDescriptor ret = describedTypes.getOrDefault(typeName, null);
        if (ret != null) {
            return ret;
        }
        if (typeName.contains(".")) {
            return null;
        }
        final String endingName = "." + typeName;
        for (String key : describedTypes.keySet()) {
            if (key.endsWith(endingName)) {
                return describedTypes.get(key);
            }
        }
        return null;
    }

    /**
     * Returns the type descriptor for the specified type name.
     *
     * @param typeName the type name to look up.
     * @return the type descriptor.
     * @throws IllegalStateException if the type is not found.
     */
    public JsonTypeDescriptor requireType(String typeName) {
        JsonTypeDescriptor type = describedTypes.get(typeName);
        if (type == null) {
            throw new IllegalStateException("Unknown descriptor type: " + typeName);
        }
        return type;
    }

    /**
     * Returns the type descriptor for the specified type name, or a fallback if not found.
     *
     * @param typeName the type name to look up.
     * @param fallback the fallback descriptor to return if not found.
     * @return the type descriptor or fallback.
     */
    public JsonTypeDescriptor getOrDefault(String typeName, JsonTypeDescriptor fallback) {
        return describedTypes.getOrDefault(typeName, fallback);
    }

    // -------------------------------------------------------------------------
    // Repository descriptor lookup
    // -------------------------------------------------------------------------
    /**
     * Checks if a repository descriptor with the specified synonym is registered.
     *
     * @param synonym the repository synonym to check.
     * @return {@code true} if the repository descriptor is registered.
     */
    public boolean containsRepoDescriptor(String synonym) {
        return synonym != null && repoDescriptors.containsKey(synonym);
    }

    /**
     * Returns the repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym to look up.
     * @return the repository descriptor, or {@code null} if not found.
     */
    public JsonModelDescriptor getRepoDescriptor(String synonym) {
        if (synonym == null) {
            return null;
        }
        return repoDescriptors.get(synonym);
    }

    /**
     * Returns the repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym to look up.
     * @return the repository descriptor, or {@code this} if not found.
     */
    public JsonModelDescriptor getRepoDescriptorOrThis(String synonym) {
        if (synonym == null) {
            return this;
        }
        return repoDescriptors.getOrDefault(synonym, this);
    }

    /**
     * Returns the repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym to look up.
     * @return the repository descriptor.
     * @throws IllegalStateException if the repository descriptor is not found.
     */
    public JsonModelDescriptor requireRepoDescriptor(String synonym) {
        JsonModelDescriptor descriptor = repoDescriptors.get(synonym);
        if (descriptor == null) {
            throw new IllegalStateException("Unknown repository descriptor for synonym: " + synonym);
        }
        return descriptor;
    }

    public void setRepoDescriptors(JsonInstance<JsonModelDescriptor> repoDescriptors) {
        this.repoDescriptors.clear();
        if (repoDescriptors != null) {
            this.repoDescriptors.putAll(repoDescriptors);
        }
    }

    // -------------------------------------------------------------------------
    // Model imports (dependent-models.md §4: B imports the PUBLIC exports of A)
    // -------------------------------------------------------------------------
    /**
     * Returns the raw model references this model imports from. {@code null} when nothing is imported - the
     * null default keeps the field out of description files (withSkippingNulls).
     *
     * @return the import references, or {@code null}.
     */
    public List<String> getImports() {
        return imports;
    }

    /**
     * Sets the import references (used by the description file parser).
     *
     * @param imports the import references, {@code null} for none.
     */
    public void setImports(List<String> imports) {
        this.imports = imports;
    }

    /**
     * Records a model reference as imported.
     *
     * @param modelRef the model reference (name/path), analog to a bundle import
     * @return this descriptor.
     */
    public JsonModelDescriptor addImport(String modelRef) {
        if (imports == null) {
            imports = new ArrayList<>();
        }
        if (!imports.contains(modelRef)) {
            imports.add(modelRef);
        }
        return this;
    }

    // -------------------------------------------------------------------------
    // Registration
    // -------------------------------------------------------------------------
    /**
     * Adds a type if the name is not already registered.
     *
     * @param type the type descriptor to add.
     * @return this model descriptor.
     */
    public JsonModelDescriptor addType(JsonTypeDescriptor type) {
        Objects.requireNonNull(type, "type");
        describedTypes.putIfAbsent(type.getTypeName(), type);
        return this;
    }

    /**
     * Adds a repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym.
     * @param descriptor the repository descriptor to add.
     * @return this model descriptor.
     */
    public JsonModelDescriptor addRepoDescriptor(String synonym, JsonModelDescriptor descriptor) {
        Objects.requireNonNull(synonym, "synonym");
        Objects.requireNonNull(descriptor, "descriptor");
        repoDescriptors.putIfAbsent(synonym, descriptor);
        return this;
    }

    /**
     * Registers the type and returns the actually stored entry.
     *
     * @param type the type descriptor to register.
     * @return the stored type descriptor.
     */
    public JsonTypeDescriptor registerAndGet(JsonTypeDescriptor type) {
        Objects.requireNonNull(type, "type");
        describedTypes.putIfAbsent(type.getTypeName(), type);
        return describedTypes.get(type.getTypeName());
    }

    /**
     * Adds all types, existing ones remain unchanged.
     *
     * @param types the collection of type descriptors to add.
     * @return this model descriptor.
     */
    public JsonModelDescriptor addAll(Collection<JsonTypeDescriptor> types) {
        Objects.requireNonNull(types, "types");
        for (JsonTypeDescriptor type : types) {
            addType(type);
        }
        return this;
    }

    /**
     * Creates a type via the factory only if it doesn't exist yet.
     *
     * @param typeName the name of the type.
     * @param supplier the supplier to create the type descriptor.
     * @return the type descriptor (existing or newly created).
     */
    public JsonTypeDescriptor computeIfAbsent(String typeName,
            java.util.function.Supplier<JsonTypeDescriptor> supplier) {
        Objects.requireNonNull(typeName, "typeName");
        Objects.requireNonNull(supplier, "supplier");

        JsonTypeDescriptor current = describedTypes.get(typeName);
        if (current != null) {
            return current;
        }

        JsonTypeDescriptor created = Objects.requireNonNull(supplier.get(), "supplier result");
        if (!typeName.equals(created.getTypeName())) {
            throw new IllegalStateException("Type name mismatch: key=" + typeName
                    + ", descriptor=" + created.getTypeName());
        }

        describedTypes.putIfAbsent(typeName, created);
        return describedTypes.get(typeName);
    }

    // -------------------------------------------------------------------------
    // Remove / Clear
    // -------------------------------------------------------------------------
    /**
     * Removes a type by its name.
     *
     * @param typeName the name of the type to remove.
     * @return the removed type descriptor, or {@code null} if not found.
     */
    public JsonTypeDescriptor removeType(String typeName) {
        if (typeName == null) {
            return null;
        }
        return describedTypes.remove(typeName);
    }

    /**
     * Removes a type descriptor.
     *
     * @param type the type descriptor to remove.
     * @return {@code true} if the type was removed.
     */
    public boolean removeType(JsonTypeDescriptor type) {
        if (type == null) {
            return false;
        }
        return describedTypes.remove(type.getTypeName(), type);
    }

    /**
     * Removes all types.
     */
    public void clear() {
        describedTypes.clear();
    }

    // -------------------------------------------------------------------------
    // Views
    // -------------------------------------------------------------------------
    /**
     * Returns an unmodifiable collection of all type descriptors.
     *
     * @return collection of all types.
     */
    public Collection<JsonTypeDescriptor> getTypes() {
        return Collections.unmodifiableCollection(describedTypes.values());
    }

    /**
     * Returns an unmodifiable set of all type names.
     *
     * @return set of type names.
     */
    public Set<String> getTypesKeys() {
        return Collections.unmodifiableSet(describedTypes.keySet());
    }

    /**
     * Returns an unmodifiable set of type entries.
     *
     * @return set of entries.
     */
    public Set<Map.Entry<String, JsonTypeDescriptor>> getTypesEntries() {
        return Collections.unmodifiableSet(describedTypes.entrySet());
    }

    /**
     * Returns an unmodifiable map of all types.
     *
     * @return map of type names to descriptors.
     */
    public Map<String, JsonTypeDescriptor> getTypeMap() {
        return Collections.unmodifiableMap(describedTypes);
    }

    /**
     * Returns repository descriptors.
     *
     * @return map
     */
    public Map<String, JsonModelDescriptor> getRepoDescriptors() {
        return repoDescriptors;
    }

    public JsonInstance<JsonTypeDescriptor> getDescribedTypes() {
        return describedTypes;
    }

    public void setDescribedTypes(JsonInstance<JsonTypeDescriptor> describedTypes) {
        this.describedTypes.clear();
        if (describedTypes != null) {
            this.describedTypes.putAll(describedTypes);
        }
    }

    /**
     * Adopts the annotation values from the raw description tree (annotation concept, decision 13). The cast based
     * parse is field driven and blind for {@code @} keys, so the values ride the raw node tree: every @ key on a
     * described type entry or field entry hands its value to the matching annotation declaration of the descriptor -
     * array elements joined line by line (javadoc style, a multi line @doc reads as several elements), an inline
     * string counts as its single line. Without a declaration the adoption creates one, so a hand edited value
     * reaches a silent model too.
     *
     * @param rawDescription the raw root node of a description file, or {@code null}
     * @return the number of adopted values
     */
    public int adoptAnnotationValues(JsonNode rawDescription) {
        if (rawDescription == null || !rawDescription.isObject()) {
            return 0;
        }
        int adopted = 0;
        final JsonNode describedTypes = rawDescription.asObjectValues().get("describedTypes");
        if (describedTypes != null && describedTypes.isObject()) {
            for (Map.Entry<String, JsonNode> entry : describedTypes.asObjectValues().entrySet()) {
                adopted += adoptTypeEntry(entry.getKey(), entry.getValue());
            }
        }
        // package-tree.md step 2 / C5: own types live in the repo trees - their @ keys ride on the tree leaves
        for (String repoField : new String[]{"classesRepo", "interfacesRepo", "enumsRepo", "strategiesRepo", "rootRepo"}) {
            final JsonNode repo = rawDescription.asObjectValues().get(repoField);
            if (repo != null && repo.isObject()) {
                adopted += adoptRepoValues(repo);
            }
        }
        return adopted;
    }

    private int adoptRepoValues(JsonNode repoNode) {
        int adopted = 0;
        final JsonNode contents = repoNode.asObjectValues().get("contents");
        if (contents != null && contents.isArray()) {
            for (JsonNode entry : contents.asArray()) {
                adopted += adoptTypeEntry(null, entry);
            }
        }
        final JsonNode subRepos = repoNode.asObjectValues().get("subRepos");
        if (subRepos != null && subRepos.isArray()) {
            for (JsonNode sub : subRepos.asArray()) {
                if (sub != null && sub.isObject()) {
                    adopted += adoptRepoValues(sub);
                }
            }
        }
        return adopted;
    }

    private int adoptTypeEntry(String mapKey, JsonNode typeEntry) {
        if (typeEntry == null || !typeEntry.isObject()) {
            return 0;
        }
        final JsonTypeDescriptor type = getType(typeNameOf(mapKey, typeEntry));
        if (type == null) {
            return 0;
        }
        int adopted = adoptValuesOf(type, typeEntry);
        for (String listName : new String[]{"constructorParams", "fields"}) {
            final JsonNode fieldEntries = typeEntry.asObjectValues().get(listName);
            if (fieldEntries == null || !fieldEntries.isArray()) {
                continue;
            }
            for (JsonNode fieldEntry : fieldEntries.asArray()) {
                if (fieldEntry == null || !fieldEntry.isObject()) {
                    continue;
                }
                final JsonFieldDescriptor field = type.getField(fieldNameOf(fieldEntry));
                if (field != null) {
                    adopted += adoptValuesOf(field, fieldEntry);
                }
            }
        }
        return adopted;
    }

    /**
     * Adopts every @ key of one entry node onto the declarations of the carrier: the array elements joined line by
     * line, or the inline string as its single line. A blank or empty value hands nothing over.
     *
     * @param carrier the carrier holding the declarations (type or field descriptor)
     * @param entryNode the raw entry node of the description
     * @return the number of adopted values of this entry
     */
    private static int adoptValuesOf(de.jare.jsoncasted.model.item.JsonAnnotationCarrier carrier, JsonNode entryNode) {
        int adopted = 0;
        for (Map.Entry<String, JsonNode> param : entryNode.asObjectValues().entrySet()) {
            final String key = param.getKey();
            if (key == null || key.length() <= 1 || !key.startsWith("@")) {
                continue;
            }
            final String annotationName = key.substring(1);
            if (annotationName.isBlank()) {
                continue;
            }
            final JsonNode value = param.getValue();
            if (value == null) {
                continue;
            }
            final String joined = value.isArray()
                    ? joinLines(value.asArray())
                    : textOrNull(value);
            if (joined == null) {
                continue;
            }
            de.jare.jsoncasted.model.item.JsonAnnotation declaration = carrier.getAnnotation(annotationName);
            if (declaration == null) {
                declaration = new de.jare.jsoncasted.model.item.JsonAnnotation(annotationName);
                carrier.addAnnotation(declaration);
            }
            declaration.setValue(joined);
            adopted++;
        }
        return adopted;
    }

    /**
     * Joins the elements of an annotation value array line by line - the javadoc style value form of the description
     * world. An empty array carries no value.
     *
     * @param values the raw array elements
     * @return the joined lines, or {@code null} when the array is empty
     */
    private static String joinLines(List<JsonNode> values) {
        final StringBuilder joined = new StringBuilder();
        for (JsonNode next : values) {
            final String text = next == null ? "" : next.asText();
            if (joined.length() > 0) {
                joined.append('\n');
            }
            joined.append(text == null ? "" : text);
        }
        return joined.length() == 0 ? null : joined.toString();
    }

    /**
     * Derives the field name of a described field entry: the fieldName entry of the raw node.
     *
     * @param fieldEntry the raw field entry node
     * @return the field name, or {@code null} when the entry carries none
     */
    private static String fieldNameOf(JsonNode fieldEntry) {
        final JsonNode name = fieldEntry.asObjectValues().get("fieldName");
        return name == null ? null : name.asText();
    }

    /**
     * Returns the text of a node, or {@code null} for blank text or missing nodes.
     *
     * @param node the node, or {@code null}
     * @return the non-blank text, or {@code null}
     */
    private static String textOrNull(JsonNode node) {
        final String text = node == null ? null : node.asText();
        return text == null || text.isBlank() ? null : text;
    }

    /**
     * Derives the type name of a described type entry: the typeName entry wins, the map key is the fallback.
     *
     * @param mapKey the key of the type entry in the describedTypes map
     * @param typeEntry the raw type entry node
     * @return the type name for the descriptor lookup
     */
    private static String typeNameOf(String mapKey, JsonNode typeEntry) {
        final JsonNode name = typeEntry.asObjectValues().get("typeName");
        final String text = name == null ? null : name.asText();
        return text == null || text.isBlank() ? mapKey : text;
    }

    // -------------------------------------------------------------------------
    // Validation
    // -------------------------------------------------------------------------
    /**
     * Validates this model descriptor.
     *
     * @throws IllegalStateException if validation fails.
     */
    public void validate() {
        if (modelName.isBlank()) {
            throw new IllegalStateException("modelName is blank");
        }

        for (Map.Entry<String, JsonTypeDescriptor> entry : describedTypes.entrySet()) {
            String key = entry.getKey();
            JsonTypeDescriptor type = entry.getValue();

            if (type == null) {
                throw new IllegalStateException("Descriptor type is null for key: " + key);
            }

            if (!key.equals(type.getTypeName())) {
                throw new IllegalStateException("Descriptor key mismatch: key=" + key
                        + ", typeName=" + type.getTypeName());
            }

            type.validate();
        }

        for (Map.Entry<String, JsonModelDescriptor> entry : repoDescriptors.entrySet()) {
            String key = entry.getKey();
            JsonModelDescriptor descriptor = entry.getValue();

            if (descriptor == null) {
                throw new IllegalStateException("Repository descriptor is null for key: " + key);
            }

            descriptor.validate();
        }
    }

    // -------------------------------------------------------------------------
    // Helper methods
    // -------------------------------------------------------------------------
    /**
     * Returns an unmodifiable list of all type names.
     *
     * @return list of type names.
     */
    public List<String> getTypeNames() {
        return Collections.unmodifiableList(new ArrayList<>(describedTypes.keySet()));
    }

    /**
     * Checks if all specified type names are contained in this model.
     *
     * @param typeNames the collection of type names to check.
     * @return {@code true} if all type names are present.
     */
    public boolean containsAllTypeNames(Collection<String> typeNames) {
        if (typeNames == null) {
            return false;
        }
        return describedTypes.keySet().containsAll(typeNames);
    }

    // -------------------------------------------------------------------------
    // Field map
    // -------------------------------------------------------------------------
    /**
     * Returns the transient field map, creating and populating it on first access.
     *
     * <p>
     * The map groups every registered {@link JsonFieldDescriptor} across all described types by its
     * {@link JsonFieldDescriptor#getFieldName() field name}. The returned map is unmodifiable.</p>
     *
     * @return unmodifiable map from field name to the list of field descriptors with that name.
     */
    public Map<String, List<JsonFieldDescriptor>> getOrCreateFieldMap() {
        if (fieldMap == null) {
            synchronized (this) {
                if (fieldMap == null) {
                    generateFieldMap();
                }
            }
        }
        return Collections.unmodifiableMap(fieldMap);
    }

    /**
     * Returns the cached map from field name to the types declaring that field, creating it together with the field
     * map if necessary. Both maps are built and published in one step, so they are always consistent with each other.
     *
     * @return an unmodifiable map from field name to the declaring types
     */
    public Map<String, List<JsonTypeDescriptor>> getOrCreateTypesByField() {
        if (typesByField == null) {
            synchronized (this) {
                if (typesByField == null) {
                    generateFieldMap();
                }
            }
        }
        return Collections.unmodifiableMap(typesByField);
    }

    /**
     * (Re)builds the transient field map from scratch.
     *
     * <p>
     * Iterates over all described types and their fields, grouping each {@link JsonFieldDescriptor} by its field name.
     * Any previous content is discarded.</p>
     */
    public void generateFieldMap() {
        // Build locally and publish only the completed maps: the fields are
        // volatile, so readers on the fast path must never observe a
        // half-filled map while another thread is still generating them.
        Map<String, List<JsonFieldDescriptor>> fieldIndex = new HashMap<>();
        Map<String, List<JsonTypeDescriptor>> typeIndex = new HashMap<>();
        for (JsonTypeDescriptor type : describedTypes.values()) {
            for (JsonFieldDescriptor field : type.getAllFields()) {
                fieldIndex.computeIfAbsent(field.getFieldName(), k -> new ArrayList<>()).add(field);
                typeIndex.computeIfAbsent(field.getFieldName(), k -> new ArrayList<>()).add(type);
            }
        }
        fieldMap = fieldIndex;
        typesByField = typeIndex;
    }

    /**
     * Clears the transient field map, releasing the cached data.
     */
    public void clearFieldMap() {
        fieldMap = null;
        typesByField = null;
    }

    // -------------------------------------------------------------------------
    // Serialization
    // -------------------------------------------------------------------------
    /**
     * Saves this model descriptor to a JSON file.
     *
     * @param filename the target JSON file path.
     * @throws JsonParseException if parsing fails during serialization.
     * @throws JsonWriteException if writing fails due to serialization errors.
     * @throws IOException if an I/O error occurs during writing.
     */
    public void saveAs(String filename) throws JsonParseException, JsonWriteException, IOException {
        File file = new File(filename);
        // package-tree.md step 2: persist the view with the reduced flat map - own types live only in rootRepo
        JsonObjectWriter.write(persistedView(), file, JsonModelDescriptorDefinition.INSTANCE, JsonModelDescriptorDefinition.getInstance().getDescriptModel());
    }

    /**
     * Saves this model descriptor to a JSON file with debug level.
     *
     * @param filename the target JSON file path.
     * @param debugLevel the debug level for controlling debug output.
     * @throws JsonParseException if parsing fails during serialization.
     * @throws JsonWriteException if writing fails due to serialization errors.
     * @throws IOException if an I/O error occurs during writing.
     */
    public void saveAs(String filename, JsonDebugLevel debugLevel) throws JsonParseException, JsonWriteException, IOException {
        File file = new File(filename);
        // package-tree.md step 2: persist the view with the reduced flat map - own types live only in rootRepo
        JsonObjectWriter.write(persistedView(), file, JsonModelDescriptorDefinition.INSTANCE, JsonModelDescriptorDefinition.getInstance().getDescriptModel(), debugLevel);
    }

    @Override
    public String toString() {
        return "JsonModelDescriptor[modelName=" + modelName
                + ", types=" + describedTypes.size()
                + ", repoDescriptors=" + repoDescriptors.size()
                + ", rootNodeCast=" + rootNodeCast + "]";
    }
}
