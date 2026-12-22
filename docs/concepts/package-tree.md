# Package Tree Concept (jc) — packages as a persisted repo tree in the model descriptor

**Status:** C5 (four level repos) implemented on `feature/repo-split-four-levels`; C4 superseded.  Complements
`dependent-models.md` (model imports / PUBLIC visibility) and feeds wjj
`docs/concepts/artifact-generation.md` + `docs/concepts/generator-as-model.md`.
Variant **C5** (§3.6, supersedes the C4 single-`rootRepo` persisted shape): four repos —
`classesRepo`/`interfacesRepo`/`enumsRepo`/`strategiesRepo`, 1:1 with the in-memory maps
`classes`/`interfaces`/`enums`/`strategies` (see `generation-levels.md` §2). M2 repos
(classes/interfaces) are generated OVERWRITE, M1a repos (enums/strategies) MERGE; the level is
read from the repo a leaf sits in — no leaf annotation.

## 1. Problem

The jc model has **no package concept**: neither `JsonClass` nor `JsonTypeDescriptor` carries a
package; the only carrier is `typeName`.

- Code-first: `cName = clazz.getTypeName()` — the FQN (`JsonModel.java:562`), e.g.
  `de.jare.musterrk.model.TarifArt`. Package is only implicitly derivable (prefix before the last dot).
- Model-first (descriptor edited in wjj): `typeName` is free text (legacy assets even use simple
  names like `Seed`). `JsonModelDescriptor.describedTypes` is a **flat map** keyed by typeName.

Humans expect the package structure as a visible tree (WYSIWYG). EMF analogon: the EPackage
hierarchy — in EMF the *container* defines the package, not the class name.

## 2. Current state (verified in code)

- `JsonModelDescriptor` fields: `modelName`, `describedTypes` (flat map typeName → JsonTypeDescriptor),
  `repoDescriptors` (map synonym → JsonModelDescriptor of imported repos — **name already taken**),
  `imports`, `rootNodeCast`, `withSelfDescription`, `definitionsRoot`.
- Basic types are pre-registered by **simple name** in `JsonModel.addBasicModel()`
  (`JsonModel.java:446-460`): `Object, String, Integer, Long, Float, Double, Boolean, int, long,
  float, double, boolean`, each with a dedicated builder. Field type references use simple names
  (`"typeName": "Double"` in model.json).
- Descriptor flags: `primitive` (`withPrimitive(isBoxOrPrimitive())`, `JsonClass.java:907`) and
  `reflective` (`JsonClass.java:908`); a type cannot be both (`JsonClass.java:201`). Field kind derives
  from this: reflective → REFERENCE, box/primitive → ATTRIBUTE, else CONTAINMENT (`JsonField.java:74`).
- **Foreign classes** (java.lang, Swing, …) encountered by reflection become full `JsonClass` entries
  with FQN and `reflective=true` and land in `describedTypes` today.
- Imported PUBLIC clones carry `origin` EXTERNAL/DEEP_EXTERNAL (`dependent-models.md` §11);
  `getJsonClass` is own-only, `getDeepClass` also serves clones.
- `JsonRepo` (bean: `repoName`, `contents: LIST<Object>`, `subRepos: LIST<JsonRepo>`) is reflectable
  via `JsonRepoModel.getOrCreateRepo()` — recursion and polymorphic contents are **proven expressible**
  in a meta-model. `@allowedTypeKeys` (`repositories.md`) can restrict `contents` children.

## 3. Decision — variant C4 (superseded by C5, §3.6): persisted repo tree, in-memory flat map stays

Options analyzed: A (typeName=FQN convention only), B (explicit `packageName` field), C1 (tree replaces
map), C2 (map stays, tree is a computed view), C3 (map + tree as dual data), **C4 (chosen)**: the
persisted descriptor carries a single root repo tree; the flat map remains in-memory as a complete
cache and keeps the non-modeled types persisted.

### 3.1 Persisted structure (C4 — superseded by C5 §3.6: four repos, no rootRepo)

```json
{
  "modelName": "RkSeed",
  "rootRepo": {
    "repoName": "",
    "contents": [],
    "subRepos": [
      { "repoName": "de", "contents": [], "subRepos": [
        { "repoName": "jare", "subRepos": [
          { "repoName": "musterrk", "subRepos": [
            { "repoName": "model", "contents": [
              { "_class": "JsonTypeDescriptor", "typeName": "TarifArt", "...": "..." } ] } ] } ] } ] } ]
  },
  "describedTypes": { "Double": { "...": "..." }, "javax.swing.JButton": { "...": "..." } },
  "imports": [ "..." ], "rootNodeCast": "de.jare.musterrk.model.RkSeed"
}
```

- `rootRepo` is a **single node, not a list**; the root repo may have `repoName = ""` (default
  package for own un-packaged types — but **never hosts basic/primitive types**, those stay in the
  flat map, §3.3); child segments must be non-empty valid Java identifiers. Field name must not be
  `repoDescriptors` (collision, §2) — proposal: `rootRepo`.
- `rootRepo` type = `JsonRepo` (same construction as `JsonRepoModel.getOrCreateRepo()` embedded into
  `JsonModelDescriptorDefinition`); `contents: LIST<Object>` holds `JsonTypeDescriptor` children
  (`_class`-tagged, heterogeneous list) — small spike to confirm writer/reader for that shape.
  Meta-model declares `@allowedTypeKeys:contents = ["JsonTypeDescriptor", "JsonRepo"]` so hard mode
  offers only type nodes and sub-repos under `contents`.
- `describedTypes` in the file holds **only non-modeled types** (§3.3). Own modeled types are persisted
  only inside the tree.

### 3.2 Boundary transforms (the only places that change shape)

- **Read** (descriptor file → in-memory): flatten `rootRepo` → `describedTypes` map with **FQN keys**,
  then a **two-way sync** (`JsonModelDescriptor.syncRepoTreeWithMap`, also re-run after Lane-C
  validation in jce `loadDescriptor`): own types that exist only in the flat map are inserted into
  the tree at their package path, tree leaves unknown to the map are flattened in — so hand-edited
  files converge and the EditNodes of the model tree see every type. The prefix collapse is not
  re-applied on load (persisted shape stays stable).
  (`repoPath + "." + simpleName`; root `""` contributes no segment). Tree leaves store the **simple
  name**; the in-memory `typeName` stays the FQN, so all lookups/`_class` values/builder wiring are
  unchanged. Legacy files with a flat `describedTypes` map (FQN keys) are accepted and migrated on
  next write (one-time converter).
- **Write** (`describe()` / generateDescription): group `JsonModel.classes` by the package prefix of
  the FQN (everything before the last dot) into nested repo nodes; leaf `typeName` = simple name.
  Non-modeled types stay in the flat map.
- **Builder-resolved packages** (implemented): a type registered under a *simple* name (no dot,
  e.g. `newJsonReflectIndividually(JsonRepo.class, "JsonRepo")`) is placed in the tree under the
  **package of the builder's real Java class** (`JsonClass.builderSingularClass()`), because that is
  what the builder resolves at runtime. The type name itself stays the simple name (flat-map key and
  link target unchanged); only the tree placement uses the resolved package. An explicit FQN in the
  type name always wins over the builder package.
- **Common-prefix collapse** (implemented, UX): after building, single-child chains that hold no
  types are collapsed into the root repo's name — if all own types live below `de.jare.jsoncasted`,
  the root repo is named `de.jare.jsoncasted` instead of `""` (wjj shows one meaningful root node).
  The collapse stops at the first node holding types, so a type in the default package (`""`) keeps
  the root unnamed. Done in place on the root object (root wood id stays stable). Package paths
  derived from the tree include the root name (`GeneratorEngine.findPackage` seeds the path with it).
  Consequence: a collapsed root has a package name, so PACKAGE scope emits `package-info.java` there,
  not `module-info.java`.
- **Resilience + warning** (implemented): when the builder cannot supply a class
  (`JsonMapBuilder.getSingularClass()` throws `UnsupportedOperationException`, manual/no builder),
  `JsonClass.builderSingularClass()` catches it and returns null — `describe()` then works with the
  name as before (default package), nothing breaks. The Lane-A model validator
  `SimpleNamePackageWarningValidator` (code `class.name.simple.no.builder.package`) reports exactly
  that fallback as a **WARNING** — basic/primitive types and the root Object are exempt (they never
  enter the tree).

### 3.3 Type classification — what stays in the persisted map

| Category | Recognition | Persisted in | Generated? |
|---|---|---|---|
| basic / primitive (`String`, `int`, `Double`…) | name in the `addBasicModel()` set, `primitive` flag | **map only — never in the tree** | never |
| foreign (Swing, AWT, java.lang classes) | **`origin` EXTERNAL/DEEP_EXTERNAL** — imported from a separate model (e.g. a swing/awt model), §3.4 | tree under source package (or map), origin set | never (rule 4, artifact-generation.md) |
| own modeled types, M2 | `origin` OWN — leaves of **`classesRepo` / `interfacesRepo`** (C5, §3.6) | **repo trees** | yes — **OVERWRITE** (`generation-levels.md`) |
| own modeled types, M1a | `origin` OWN — leaves of **`enumsRepo` / `strategiesRepo`** (C5, §3.6) | **repo trees** | yes — **MERGE** (structured, user code preserved; `generation-levels.md` §4) |

### 3.4 Ownership decision (decided)

Own vs. foreign is decided by **model imports, not by package heuristics** — there is no
`basePackage`:

- A model that reflects Swing/AWT classes directly (they land with `origin` OWN, `java.*`/
  `javax.*` FQN) is **code-first only** — fine for deserialization/configuration, not for codegen.
- **Model-first + codegen** requires foreign UI types (Font, Color, …) to live in a **separate
  model** that the main model imports (`importPublics`, `dependent-models.md` §11) — they arrive as
  EXTERNAL/DEEP_EXTERNAL clones, sit in the tree under their source package (turquoise in wjj, F6)
  and are never generated. The tree is therefore unambiguous: own types in the tree, foreign
  types marked EXTERNAL.
- Whoever defines a Font/Color **in the own model** gets it generated — that is their mistake
  (documented here). Optional guard: a validator warning on OWN types under `java.*`/`javax.*`
  ("looks foreign — move to a separate imported model if you want codegen").
- The **basic/primitive types stay special**: `int`, `double`, `String`, … are not classified by
  `origin` — they are recognized by the `addBasicModel()` name set and land **only in the flat
  `describedTypes` map, never in the `rootRepo` tree**. The `""` root is the default package for own
  un-packaged types only — no `basePackage` for classes.

- Simple-name uniqueness: keep the current **globally unique simple name** rule (builder resolves
  simple → FQN when unique); package-scoped uniqueness would be a builder change — deferred.

### 3.5 In-memory invariants

- The `describedTypes` map is **always complete** in-memory (flattened tree + non-modeled entries);
  all consumers (`getDescribedTypes()` in jc/jce/wjj: `EditBundle`, `JsonTreeConverter`,
  `ModelViewController`, python_api export/import) keep working unchanged.
- Rename semantics: renaming a package segment = change `repoName` (FQN is computed, nothing else to
  rewrite); renaming a type = change the simple name in the tree + the map key, link-aware as today.
  **C5:** the same package path may exist in several of the four repos — a segment rename must be
  applied to the same path in ALL four repos (wjj rename handler propagates), otherwise the package
  paths diverge and `package-info.java` would be emitted twice (engine dedups identical paths only).

### 3.6 Variant C5 — four repos, 1:1 with the level maps (chosen; supersedes the C4 persisted shape)

Decision (see `generation-levels.md` §2): the persisted descriptor carries **four repo fields** —
`classesRepo`, `interfacesRepo`, `enumsRepo`, `strategiesRepo` — one per in-memory map, 1:1. The
generation level is **structural**: a leaf under `classesRepo`/`interfacesRepo` is M2 (OVERWRITE),
under `enumsRepo`/`strategiesRepo` it is M1a (MERGE). No `genKind` leaf attribute, no file-level
`level` field. This removes the heterogeneous `contents` routing, the leaf-kind sync and the
mixing risk of the single-tree C4 shape.

- **Write** (`describe()`): classify each OWN non-primitive type — strategy marker →
  `strategiesRepo`; non-empty `permittedValues` → `enumsRepo`; `implementors` non-empty
  (interface) → `interfacesRepo`; else → `classesRepo`. Package grouping + common-prefix collapse
  run **per repo** (each repo root may be `""`).
- **Read**: each repo flattens into its map; the in-memory `describedTypes` stays the complete
  cache (all four maps + non-modeled entries). There is **no legacy `rootRepo`** — the C4
  single-root shape was removed in the develop phase without migration (one-time conversion of
  the sandbox assets); files without repo keys are treated as flat-map legacy and get the four
  repos built in-memory on load.
- **`generators`** on the descriptor is a map `classes|interfaces|enums|strategies → genSetKey`.
- **Package dedup**: the same package path may occur in several repos (class + enum in one
  package). `scope = PACKAGE` emits `package-info.java` **once per package** (dedup over the union
  of all four repo paths; e.g. anchored at `classesRepo`).
- **wjj model view**: four top-level nodes (Classes / Interfaces / Enums / Strategies), each a
  repo tree with its level badge.

## 4. Impact on the generator (wjj `generator-as-model.md`)

The generator reads the package from the tree: output file path = package segments as directories +
`{simpleName}{kindSuffix}.java`; `package` statement = repo path; imports collected from referenced
types. Foreign/basic/EXTERNAL types are referenced but never generated.

## 5. wjj UX

The model editor (F6/model view) currently edits the **flat map** (`ModelViewController`,
`JsonJackNodePaths`, `JsonJackTreeCellRenderer`). Target: edit the `rootRepo` tree directly
(drag & drop moves a type between packages, rename of a segment renames the package); the map is
re-flattened after each command. This is the main refactoring effort — jc core is untouched.

## 6. Open items

- [x] **Step 1 (done, `feature/generation-repo-tree`)**: meta-model carries `rootRepo` (JsonRepo registered
      in `JsonModelDescriptorDefinition`, `contents`/`subRepos` definitional lists);
      `JsonModel.describe()` presses OWN non-primitive types into the nested tree by package prefix
      (basic/primitive/root-Object/EXTERNAL clones stay in the flat map; in-memory map stays complete);
      `JsonModelDescriptor.flattenRepoTrees()` is the read helper; roundtrip covered by
      `RepoTreeDescriptorNGTest` (jc suite 288/288). Field name chosen: `rootRepo`.
- [x] Field name: **`rootRepo`** (avoids the `repoDescriptors` collision).
- [x] Spike: `JsonTypeDescriptor` as `_class`-tagged element of `contents: LIST<Object>` in the
      meta-model — writer + reader + wjj hard-mode add menu (done with C4 step 1; C5 keeps it per repo)
- [x] Own/foreign classification: **decided** (§3.4) — via `origin` EXTERNAL/DEEP_EXTERNAL from
      model imports, no `basePackage` needed. Optional: validator warning on OWN `java.*`/`javax.*` types.
- [x] **Step 2 (done, `feature/generation-repo-tree` jc+jce)**: persisted `describedTypes` drops own
      types — `JsonModelDescriptor.persistedView()` is the write view (`saveAs` writes it), so each type
      id occurs once in the file (no more duplicate-id warning). Read side: `normalizeRepoTree()`
      (flatten tree into map; builds the tree from the map for legacy flat-map files — both file shapes
      accepted). `adoptAnnotationValues` also walks the `rootRepo` tree. jce hook:
      `JsonTreeConverter.loadDescriptor` calls `normalizeRepoTree()`. jc 289/289, jce 298/298.
- [x] Migration of existing `*_model.json`: `rootRepo` removed without legacy support (develop
      cleanup); the one sandbox asset carrying it was converted once (`rootRepo` → `classesRepo`);
      flat-map files (no repo keys) still load — the four repos are built in-memory on normalize.
- [x] wjj model view with C5: the model view is the descriptor file's own EditTree, so the four
      level repos render as trees directly; `ModelViewController` type index now also indexes
      repo-`contents` list leaves (was map-key-only) — test `modelViewIndexesTypesFromFourRepoTrees`.
      Package-segment rename propagation across all four repos: jc
      `JsonModelDescriptor.renameRepoSegment(path, newSegment)` (test
      `renameRepoSegmentPropagatesAcrossAllLevelRepos`); the wjj rename-menu wiring onto it is the
      remaining UI step.
- [x] **C5 four-repo persisted shape** (`feature/repo-split-four-levels`, done): `classesRepo`/
      `interfacesRepo`/`enumsRepo`/`strategiesRepo` fields on `JsonModelDescriptor` + meta-model,
      `describe()` classification per §3.6, `rootRepo` removed entirely (no legacy field),
      `generators` as repo→key map, PACKAGE-scope dedup in the engine, `strategies` map on
      `JsonModel` (`generation-levels.md` §2).
- [x] Roundtrip test: `describe()` → tree file → read → flatten → same FQN map
      (`RepoTreeDescriptorNGTest`, step 1).
