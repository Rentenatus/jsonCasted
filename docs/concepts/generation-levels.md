# Generation Levels (M2 / M1a / M1b) — model extension with `strategies` + `enums` + `generators` (jc)

**Status:** decided in discussion (Konzeptpapier „Die drei Generierungsebenen im JSON-Projekt",
2026-12-20), concept only — not yet implemented. Complements `package-tree.md` (repo tree),
`dependent-models.md` (imports/visibility), `validation.md` (lanes), and feeds wjj
`docs/concepts/generator-as-model.md` + `docs/concepts/artifact-generation.md`.

## 1. Decision — three levels, two generation modes

The instance level M1 splits into two roles with fundamentally different processing
(deliberate deviation from EMF, where everything M1 is treated alike):

| Level | Role | Processing | Technology |
|---|---|---|---|
| **M2** | model generation — define the language/domain | **OVERWRITE** (wholesale) | generator, meta-model → code |
| **M1a** | strategy modeling — calculators/enums with behavior | **MERGE** (structured, user code preserved) | 3-way AST merge (JavaParser), optional agent |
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
- **`generators: LIST<GeneratorAssignment>`** on `JsonModel` (and mirrored on
  `JsonModelDescriptor`) — the assignment of model maps to generator keys:

```json
"generators": [
  { "target": "CLASSES",    "key": "m2-pojo" },
  { "target": "INTERFACES", "key": "m2-pojo" },
  { "target": "STRATEGIES", "key": "m1a-strategy" },
  { "target": "ENUMS",      "key": "m1a-enum" }
]
```

`key` resolves to a `GeneratorSet` **within the same bundle** (or an imported generator bundle via
`_woodLink`, see generator-as-model §4). If `generators` is absent: default assignment —
classes/interfaces → built-in M2 overwrite generator; strategies/enums → built-in M1a merge
generator. One GeneratorSet language for both levels; the difference is the `mode` on the
generator, not the template language.

### 2.1 Mini example — what is read where (leaf vs. file)

```json
// M2 model file rk-seed_model.json — leaves carry genKind CLASS/INTERFACE → OVERWRITE
{ "modelName": "RkSeed", "level": "M2",
  "rootRepo": { "repoName": "de.jare.musterrk.model", "subRepos": [], "contents": [
    { "_class": "JsonTypeDescriptor", "typeName": "Calculator", "genKind": "INTERFACE" },
    { "_class": "JsonTypeDescriptor", "typeName": "Tarif",      "genKind": "CLASS" } ] },
  "generators": [ { "target": "CLASSES", "key": "m2-pojo" }, { "target": "INTERFACES", "key": "m2-pojo" } ] }

// M1a strategy file rk-strategies_model.json (same bundle, imports the M2 file) —
// leaves genKind STRATEGY/ENUM → MERGE; strategies may declare implements of M2 interfaces
{ "modelName": "RkStrategies", "level": "M1a", "imports": ["rk-seed_model.json"],
  "rootRepo": { "repoName": "de.jare.musterrk.strategy", "subRepos": [], "contents": [
    { "_class": "JsonTypeDescriptor", "typeName": "Beitragskalkulator", "genKind": "STRATEGY",
      "implements": ["de.jare.musterrk.model.Calculator"] },
    { "_class": "JsonTypeDescriptor", "typeName": "Tarifart", "genKind": "ENUM",
      "permittedValues": ["BASIS", "KOMFORT"] } ] },
  "generators": [ { "target": "STRATEGIES", "key": "m1a-strategy" }, { "target": "ENUMS", "key": "m1a-enum" } ] }

// M1b instance file produkt-42.json — no rootRepo/describedTypes/level, only _woodModel → deserialize only
{ "_woodModel": "rk-seed_model.json", "_woodObjectId": "42", "produktArt": "KOMFORT",
  "kalkulator": { "_woodLink": "rk-strategies_model.json::3" } }
```

Reading rules:

- **Leaf** → `genKind`: CLASS/INTERFACE = M2 artifact (OVERWRITE), ENUM/STRATEGY = M1a artifact
  (MERGE), `origin` EXTERNAL/DEEP_EXTERNAL = referenced only, never generated.
- **File** → has `rootRepo`/`describedTypes` = model file; `level` = M1a as soon as any OWN leaf is
  ENUM/STRATEGY, else M2 ("one file, one level" — own leaves of the other kind are a validator
  ERROR); the persisted `level` must match the leaves. Only `_woodModel` and no descriptor keys →
  **M1b** instance. Both descriptor keys and `_woodModel` in one file → ERROR (no silent mixing).

**Descriptor / repo tree** (`package-tree.md` C4): strategies and enums are leaves of the same
`rootRepo` tree as classes, distinguished by a leaf attribute **`genKind: CLASS | INTERFACE | ENUM |
STRATEGY`**. Flattening routes leaves by `genKind` into the four in-memory maps; `describe()`
derives `genKind` from the source map. Basic/primitive and EXTERNAL/DEEP_EXTERNAL entries stay in
the flat map as today and are never generated.

## 3. Mode and scope rules (hard, validator-enforced — see `validation.md` §8 additions)

- An assignment `target = CLASSES|INTERFACES` must reference a generator with `mode = OVERWRITE`
  and scope path ending in `TYPE`/`CLASS`.
- An assignment `target = STRATEGIES|ENUMS` must reference a generator with `mode = MERGE` and
  scope path ending in `STRATEGY` / `ENUM` (new scope kinds, generator-as-model §2).
- `implements` of a strategy must reference OWN M2 interfaces/classes (EXTERNAL clones forbidden —
  consistent with the construct guards).
- `generators[].key` must resolve inside the bundle (unknown key → ERROR).
- Disjointness: the same generator key must not be assigned to both an M2 and an M1a target
  (one file, one owner — M2 and M1a never touch the same class).

## 4. Output semantics

- **OVERWRITE (M2):** `targetRoot` (default `src-gen/`) regenerated wholesale — deterministic,
  idempotent, as today (generator-as-model §6).
- **MERGE (M1a):** per target file, three-way **structured merge**:
  - `base` = sidecar `.gen/<file>.base` — snapshot of the last generator output for that file
    (stored in the bundle, not in the code; no `@generated` control markers — `@generated` is
    allowed **only as doc notation** in the header, never as merge control);
  - `ours` = newly generated content; `theirs` = current file with user edits;
  - parse all three with **JavaParser** (AST, member matching by signature, not text position;
    `LexicalPreservingPrinter` keeps user formatting);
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

A bundle may carry **two model files**: the M2 model file (classes/interfaces, `mode: "model-first"`
bundle flag) and the M1a strategy file (enums + strategies + their `generators` assignments) in the
same bundle — the validator checks the disjointness rules bundle-wide, so "same bundle" is the
minimum enforcement boundary, "one file in the model" stays the goal. Generator settings can be
anchored for the whole model in the bundle; the strategy file describes repos with strategies and
enum entries (e.g. `Tarifierungsart`).

## 6. Phase-2 agent (optional)

Deterministic merge always runs first and guarantees a compilable result. Only `OPEN` conflicts
go to the agent when `settings.agentMerge = true`: a WoodHarness quest (jsonCasted_harnes,
host-agnostic, depends only on jc) operating on base/ours/theirs with full trace (`calls[]`);
result is shown as a diff in the existing wjj diff view before writing. Mergiraf/Spork/s3m/
IntelliMerge (GumTree-based structured merge) are options for the agent's toolbox and as a git
merge driver for generated files — the deterministic core stays our own JavaParser merge.

## 7. Cross-references

- `package-tree.md` — repo tree hosts `genKind`-marked leaves, classification table extended (§3.3)
- `definitions.md` — `JsonModel` maps incl. `strategies`, `generators`
- `validation.md` — new hard rules (§3 above)
- wjj `generator-as-model.md` — scope kinds `STRATEGY`/`ENUM`, `mode` OVERWRITE/MERGE, sidecar base
- wjj `artifact-generation.md` — bundle `mode` flag, two-file bundles, non-goals revised
