# Generation Levels (M2 / M1a / M1b) — model extension with `strategies` + `enums` + `generators` (jc)

**Status:** decided in discussion (Konzeptpapier „Die drei Generierungsebenen im JSON-Projekt",
2026-12-20). The model side is **implemented** on `feature/repo-split-four-levels`: `strategies`
map on `JsonModel`, four level repos (`classesRepo`/`interfacesRepo`/`enumsRepo`/`strategiesRepo`)
with structural level, `renameRepoSegment` propagation, engine scope/import handling
(package-tree.md §3.6). The MERGE engine itself is **implemented** (phase 1, deterministic —
sidecar base `.gen/<file>.base`, lite-parser 3-way signature merge, abort policy, run report; §4),
the phase-2 agent (§6) is still open. Complements `package-tree.md`,
`dependent-models.md` (imports/visibility), `validation.md` (lanes), and feeds wjj
`docs/concepts/generator-as-model.md` + `docs/concepts/artifact-generation.md`.
Headless build frontend (mvn) for this engine: `maven-plugin.md` (concept, not yet implemented).

## 1. Decision — three levels, two generation modes

The instance level M1 splits into two roles with fundamentally different processing
(deliberate deviation from EMF, where everything M1 is treated alike):

| Level | Role | Processing | Technology |
|---|---|---|---|
| **M2** | model generation — define the language/domain | **OVERWRITE** (wholesale) | generator, meta-model → code |
| **M1a** | strategy modeling — calculators/enums with behavior | **MERGE** (structured, user code preserved) | 3-way signature merge (jc lite parser), optional agent |
| **M1b** | setting modeling — products that use strategies | **no generation**, deserialization only | runtime loader (JSON), refs via stable wood ids |

Hard rule: **M2 artifacts are always overwritten; M1a artifacts are always merged.** There is no
CREATE_ONLY shortcut and no per-file opt-out — the level decides the mode, not the user.

- M2 owns `classes` + `interfaces` of the model. The **calculator structure stays in M2**, e.g. as
  an interface (`Calculator`-like): type check, dispatch, registration are generated.
- M1a owns `strategies` + `enums`. A **strategy is a class-like entry that declares
  `implements <M2 interface>`** — the M1a file is allowed to carry user methods (calculator logic,
  enum methods); the generator merges around them.
- M1b is pure configuration (which calculator instances, which parameters, which combination),
  referencing M1a instances by stable id/URI (`_woodObjectId`/`_woodLink`). No rebuild on change.
  This is our existing code-first deserialization — unchanged.

Separation test per modeled type: does behavior depend on it (even indirectly via dispatch)? → M1a.
Only nature + parameters? → M1b. Watch the typical mis-development: products slowly gaining logic.

## 2. Model extension

`JsonModel` today: `classes`, `interfaces`, `enums` (map of `JsonClass`), `repoModels`.
New:

- **`strategies: HashMap<String, JsonClass>`** — strategy entries (class-like: fields, an
  `implements` list referencing M2 interfaces, visibility). Registered via
  `addStrategy(...)` / `getJsonStrategy(key)`.
- `enums` already exists in code (`newJsonEnumByName`, `getJsonEnum`) — now classified as **M1a**
  (enum entries user-editable in the model, enum *methods* user-editable in the generated file).
- **`generators` is a plain map repo→generatorKey** on `JsonModel` (mirrored on
  `JsonModelDescriptor`):

```json
"generators": { "classes": "m2-pojo", "interfaces": "m2-pojo",
                "strategies": "m1a-strategy", "enums": "m1a-enum" }
```

The key resolves to a `GeneratorSet` **within the same bundle** (or an imported generator bundle
via `_woodLink`, see generator-as-model §4). Absent entries get the default: classes/interfaces →
built-in M2 overwrite generator; strategies/enums → built-in M1a merge generator. One GeneratorSet
language for both levels; the difference is the `mode` on the generator, not the template language.

**Implementation status (jc, `feature/repo-split-four-levels`):** the `generators` map exists on
`JsonModel` (`addGenerator(repoKey, key)`) and `JsonModelDescriptor` (a `JsonInstance<String>`, so
it survives the writer's `JsonMap` cast; persisted via `persistedView()` and the meta-model field
in `JsonModelDescriptorDefinition`, `map[${size}]` display). Keys are **`GeneratorSet.name` values,
never file names** — resolved by `de.jare.jsoncasted.gen.engine.GeneratorSets`
(`indexByName`/`resolve`/`require`, duplicate or blank names → `GenException`,
`loadFromDir` indexes a bundle's `gen` partition). The engine entry point
`GeneratorEngine.generate(descriptor, keyResolver)` dispatches per level repo
(`modeOfRepoKey`: classes/interfaces → WHOLESALE, enums/strategies → MERGE), restricts the run to
the active repo's leaves, and without a `generators` map falls back to the single default set over
all own types (previous behavior); the mode is tagged onto every artifact
(`GenArtifact.mode`) and M1a artifacts are written by the MergeEngine three-way merge (§4), so M1a
files are never silently overwritten. Tests: `GeneratorKeyWiringNGTest` (9).

**Generator imports from a base bundle (generator-as-model.md §4, implemented):** keys also resolve
against the `gen` partitions of the bundle's `.woodbundle.json` `imports` (via `BundleResolver`,
see `GeneratorSets.loadForBundle`) — the own bundle's generator document with the same name wins
(override, warned); unresolved imports warn but never block. `RefNode` fragments resolve across
bundles via `self::id` / `<bundle>::id` / `<fileBase>::id` registrations. Tests:
`GeneratorBundleImportNGTest` (5).

`JsonRepo` tree). The **level is structural, not annotated**: a leaf under `classesRepo`/
`interfacesRepo` is M2 (OVERWRITE), under `enumsRepo`/`strategiesRepo` it is M1a (MERGE). There is
no `genKind` leaf attribute and no file-level `level` — what a leaf is, is read from the repo it
sits in. Classification on write (`describe()`): OWN + strategy marker → strategiesRepo; OWN +
non-empty `permittedValues` → enumsRepo; OWN + `implementors` (interface) → interfacesRepo; else →
classesRepo. Basic/primitive, root Object and EXTERNAL/DEEP_EXTERNAL entries stay in the flat
`describedTypes` map as today and are never generated. (The old C4 single-`rootRepo` shape no
longer exists — develop-phase cleanup removed it without migration.)

### 2.1 Mini example — what is read where (repo vs. file)

```json
// model file rk_model.json — four repos, 1:1 with the maps; level read from the repo
{ "modelName": "Rk",
  "classesRepo":    { "repoName": "de.jare.musterrk.model", "subRepos": [], "contents": [
      { "_class": "JsonTypeDescriptor", "typeName": "Tarif" } ] },
  "interfacesRepo": { "repoName": "de.jare.musterrk.model", "subRepos": [], "contents": [
      { "_class": "JsonTypeDescriptor", "typeName": "Calculator", "implementors": ["…Beitragskalkulator"] } ] },
  "enumsRepo":      { "repoName": "de.jare.musterrk.model.def", "subRepos": [], "contents": [
      { "_class": "JsonTypeDescriptor", "typeName": "Tarifart", "permittedValues": { "BASIS": "BASIS", "KOMFORT": "KOMFORT" } } ] },
  "strategiesRepo": { "repoName": "de.jare.musterrk.strategy", "subRepos": [], "contents": [
      { "_class": "JsonTypeDescriptor", "typeName": "Beitragskalkulator",
        "implements": ["de.jare.musterrk.model.Calculator"] } ] },
  "generators": { "classes": "m2-pojo", "interfaces": "m2-pojo",
                  "strategies": "m1a-strategy", "enums": "m1a-enum" } }

// M1b instance file produkt-42.json — no *Repo/describedTypes keys, only _woodModel → deserialize only
{ "_woodModel": "rk_model.json", "_woodObjectId": "42", "produktArt": "KOMFORT",
  "kalkulator": { "_woodLink": "rk_model.json::3" } }
```

Reading rules:

- **Leaf** → the repo it sits in: `classesRepo`/`interfacesRepo` = M2 artifact (OVERWRITE),
  `enumsRepo`/`strategiesRepo` = M1a artifact (MERGE), `origin` EXTERNAL/DEEP_EXTERNAL = referenced
  only, never generated.
- **File** → has any `*Repo`/`describedTypes` = model file (M2 and M1a repos may coexist — the level
  is per repo, so no mixing problem). Only `_woodModel` and no descriptor keys → **M1b** instance.
  Both descriptor keys and `_woodModel` in one file → ERROR (no silent mixing).

## 3. Mode and scope rules (hard, validator-enforced — see `validation.md` §8 additions)

- `generators["classes"|"interfaces"]` must reference a generator with `mode = OVERWRITE` and
  scope path ending in `TYPE`/`CLASS`; `generators["strategies"|"enums"]` must reference
  `mode = MERGE`; the scope is REPO + `modeOfRepoKey` (the Scope enum has no
  STRATEGY/ENUM kinds — generator-as-model §9) The level is read from the repo the leaf sits in (§2), so no per-leaf
  annotation is validated.
- `implements` of a strategy (leaf in `strategiesRepo`) must reference OWN M2
  interfaces/classes (EXTERNAL clones forbidden — consistent with the construct guards).
- Every `generators` value must resolve to a generator set inside the bundle (unknown key → ERROR).
- Disjointness: the same generator key must not be assigned to both an M2 repo
  (`classes`/`interfaces`) and an M1a repo (`strategies`/`enums`) — one generated file, one owner;
  M2 and M1a never touch the same class.

## 4. Output semantics

- **OVERWRITE (M2):** `targetRoot` (default `src-gen/`) regenerated wholesale — deterministic,
  idempotent, as today (generator-as-model §6).
  - **MERGE (M1a):** per target file, three-way **structured merge** (implemented, phase 1 — see
    `de.jare.jsoncasted.gen.engine.MergeEngine` + `de.jare.javaparser.lite.merge.LiteThreeWayMerger`):
  - `base` = sidecar `.gen/<file>.base` — snapshot of the last generator output for that file
    (stored in the bundle, not in the code; no `@generated` control markers — `@generated` is
    allowed **only as doc notation** in the header, never as merge control);
  - `ours` = newly generated content; `theirs` = current file with user edits;
  - parse all three with the jc **lite Java parser** (`de.jare.javaparser.lite`, AST, member matching
    by signature, not text position; bodies compare whitespace-insensitively, `bodyRaw` is printed
    verbatim — deviation from the original JavaParser/`LexicalPreservingPrinter` plan: declaration
    formatting is normalized by `JavaLitePrinter`, method bodies and leading comments survive);
  - merge: members added by gen → insert; removed by gen and untouched by user → remove;
    signature changed + user body unchanged → take gen; body changed by both → **conflict**:
    default keep-user + report entry, or `OPEN` when `settings.agentMerge = true`;
  - write atomically (temp file + move, cf. harness `AtomicFileWrite`); the sidecar is updated to
    the new `ours` after a successful write.
- **Abort policy (per file, never global):** `theirs` unparseable → skip file, keep old, ERROR in
  the run report + wjj validation marker on the generator node. No sidecar and file exists →
  additive-only fallback (insert missing members, never delete/overwrite). Merge result
  unparseable → abort file, keep old, ERROR with conflict list. The generator never leaves
  non-compilable code behind.
- Run report = JSON (`param:`-style internal document + wjj markers): file → ok / skipped / error +
  conflicts.

## 5. Bundle layout

A model file carries the four repos (`classesRepo`/`interfacesRepo`/`enumsRepo`/`strategiesRepo`,
C5) — M2 and M1a may coexist in one file, since the level is per repo. A bundle with
`mode: "model-first"` may alternatively split them into separate M2/M1a model files; the validator
checks the disjointness rules bundle-wide, so "same bundle" is the minimum enforcement boundary.
Generator settings can be anchored for the whole model in the bundle (`generators` repo→key map);
the M1a repos describe strategies and enum entries (e.g. `Tarifierungsart`).

**Read/write asymmetry (F6):** the transient strategy marker exists only on the write path
(`JsonModel.describe`); a leaf read from a file is classified by the repo it sits in — repo
membership is authoritative on read, the marker is never serialized.

## 6. Phase-2 agent (optional)

Deterministic merge always runs first and guarantees a compilable result. Only `OPEN` conflicts
go to the agent when `settings.agentMerge = true`: a WoodHarness quest (jsonCasted_harnes,
host-agnostic, depends only on jc) operating on base/ours/theirs with full trace (`calls[]`);
result is shown as a diff in the existing wjj diff view before writing. Mergiraf/Spork/s3m/
IntelliMerge (GumTree-based structured merge) are options for the agent's toolbox and as a git
merge driver for generated files — the deterministic core stays our own lite-parser merge.

## 7. Cross-references

- `package-tree.md` — C5: four repos (`classesRepo`/`interfacesRepo`/`enumsRepo`/`strategiesRepo`)
  replace the single C4 `rootRepo`; classification table extended (§3.3)
- `definitions.md` — `JsonModel` maps incl. `strategies`, `generators`
- `validation.md` — new hard rules (§3 above)
- wjj `generator-as-model.md` — scope REPO + `modeOfRepoKey`, `mode` OVERWRITE/MERGE, sidecar base, lite-parser 3-way merge
- wjj `artifact-generation.md` — bundle `mode` flag, two-file bundles, non-goals revised
