# Concept: Dependent Models — Export/Import of PUBLIC Types and ID Assignment at Birth

**Status**: decided and implemented (develop phase). The old export set (`addExport`/`addExportFrom`/`addAllPublic*`, runtime-only, never serialized, no production consumers) was removed — PUBLIC on the visibility is the only export rule.
**Affected projects**: `jsonCasted` (model, visibility, writer), `jsonCasted_edit` (builder/phase 2, AddNodeCommand, validator), `WoodJsonJack` (editor visibility). Doc cross-references see §9.

---

## 1. Starting point / problem

Two models redundantly describe the same domain interface, e.g.:

- Model A (compute core part 1): `Tarif` → `Basistein` → `TarifTarifierung`
- Model B (part 2): `Produkt` → `Tarif` → `ProduktTarifierung`

Defining `Tarif` in both models makes the system unstable (two definitions of the same identity, drift on changes, reroll/diff ambiguous). Desired: define `Tarif` **once** in A, export it as PUBLIC, import it in B — and record the model dependency B→A.

## 2. Target state

- A type is defined exactly once; dependent models **import** the exports of the base model.
- Only types explicitly marked PUBLIC are exportable/referenceable — everything else is PROTECTED (internal).
- Instances of PUBLIC types get their wood ID **at birth** — no matter whether the object is created via editor, server or writer.
- Phase 2 (deserialization) assigns no IDs, it trusts clean modeling; a validator reports violations.

## 3. Visibility: PUBLIC / PROTECTED (semantic extension)

`JsonTypeVisibility` (jc, `model/JsonTypeVisibility.java`) sits on every `JsonType` (`getVisibility()`, `asPublic()`, `asProtected()`); it is consumed by the clone-at-import (`importPublics` + origin key, §11) and the descriptor visibility. The former export set of `JsonModel` was removed as obsolete.

**Extended meaning (decided):**

| Value | Meaning |
|---|---|
| `PUBLIC` | Type is visible in the repo, **exportable into other models** and **potentially referenceable** — instances of this type get a wood ID at birth |
| `PROTECTED` | Only visible to submodules/child models; not exportable, no ID guarantee |

**Default flips to `PROTECTED`** (`JsonClass.java:97,129` etc.): only types explicitly set to PUBLIC (e.g. `Tarif`) leave the model. Existing behavior breaks deliberately (develop phase, small blast radius).

Two mechanisms are to be distinguished (see also §8):
- **Intra-model inheritance**: `newJsonReflect(clazz, parent)` / `JsonClass.addFromSuperclass(parent)` — fields inherit within one model.
- **Inter-model export**: PUBLIC visibility + import (`importPublics`, this concept) — types are shared between models.

## 4. Export/import mechanics

1. **Export**: base model A marks `Tarif` via `asPublic()` — PUBLIC alone is the export rule (the former export set is removed).
2. **Import**: dependent model B declares the dependency — new in the descriptor: `JsonModelDescriptor.imports` (list of model references, analogous to bundle `imports` in `project-imports.md`). This makes B→A machine-readable (editor, reroll, diff, BAK see the chain).
3. **Cross-model type resolution (clone-at-import, §11)**: `importPublics(A)` deep-clones A's PUBLIC types plus the transitive closure once into B (origin EXTERNAL/DEEP_EXTERNAL, persisted in B's model.json). Afterwards A is irrelevant — B is self-contained.

## 5. Two views on the models (separate layers)

- **Type layer** (editor + builder phase 1, hard parse/validation): only B + A.export visible. B parses fields of type `Tarif` against A's exported descriptors.
- **Instance layer** (builder phase 2, link resolution): B's builder does not know A's internal (PROTECTED) types. A is already deserialized and present as an id→object map (for us `EditLinkingSet.objectIdMap`/`linkMap`, cross-file in wjj via `EditBundle.resolveLink`). `_woodLink: "a::id"` resolves in B only against this map and hangs the reference in — without building Tarif classes.

## 6. ID assignment: at birth, at two write sites

PUBLIC ⇒ the instance has a wood ID from birth. It is assigned at exactly two sites:

1. **Editor/UI on creation**: `AddNodeCommand` (jce) — a new node with a PUBLIC type immediately gets an `IdGenerator` ID.
2. **Writer/serialization** (jc, `DefinitionsContext`/`ObjectWriteWalker`): at the latest when writing, every PUBLIC object gets its ID — so objects created server-/API-side are identity-bearing too.

**Phase 2 (deserialization) is a pure consumer**: it reads IDs, assigns none. A missing ID on a PUBLIC instance = modeling error, reported by the validator `model.woodId.missingOnPublicType` (missing IDs otherwise create invisible objects — e.g. Tarife that cannot be linked anywhere).

## 7. Comparison with EMF

EMF/XMI: containment children have **no** ID (inline serialized); ID only on cross-resource reference. Our model: PUBLIC type ⇒ ID at birth (eager within exposed types), because links in wjj are first-class and reroll/diff/BAK need stable identity from birth. PROTECTED corresponds to EMF's containment (no identity, inline).

## 8. Relation to existing concepts

- `definitions.md`: definitions scope at object level (CONTAINMENT inline vs. reference) — orthogonal; the wood ID is the identity, `JsonDefinitions` the place.
- `repositories.md`: repos with `@allowedTypeKeys`; visibility stays at type level, allowedTypeKeys at repo level.
- `wood-id-notation.md`: `<"id">` notation, ID-assignment policy on the field (write side, `DefinitionsContext`); §6 of this concept extends it with "ID at birth for PUBLIC".
- `project-imports.md` (wjj): bundle imports as the analogon for model imports (`JsonModelDescriptor.imports`).

## 9. Open points / TODO

- [x] Default `PUBLIC`→`PROTECTED` flipped in `JsonClass`/`JsonInterface` (`JsonUnknown` was already PROTECTED).
- [x] `JsonModelDescriptor.imports` field + meta-model (`JsonModelDescriptorDefinition`: `imports` as string list, null default, written only on imports).
- [x] Cross-model type resolution: **clone-at-import, model level** implemented (§11, done) — `importPublics` deep-clones PUBLIC types + closure with origin EXTERNAL/DEEP_EXTERNAL into `classes` (no descriptor side effect); the file stays self-contained. F6 implemented (done): model view only — wjj renders EXTERNAL/DEEP_EXTERNAL type entries with link turquoise (`JsonJackTreeCellRenderer.hasExternalOrigin`, last priority after error/warning); the instance view needs nothing extra (link stubs are already turquoise). Advisor (jce `HardEditAdvisor`): DEEP_EXTERNAL fields are not offered at all, EXTERNAL only as reference/link stub.
- [x] ID assignment: editor-side in the funnel `EditTree.addChild` (jce — covers `AddNodeCommand`, paste, undo-of-delete), writer-side in `ObjectWriteWalker.writeObjectProf`/`prefixedWoodId` (jc).
- [x] Validator `model.woodId.missingOnPublicType` (`PublicTypeWoodIdValidator`, jce, registered in `CoreEditValidatorContributor`).
- [x] Visibility **tested for the first time** (`PublicTypeWoodIdNGTest`, jc: default PROTECTED, asPublic, writer ID on PUBLIC containment, INLINE/PREFIXED, descriptor roundtrip). Export set removed.
- [x] Cross-references in `repositories.md`, `definitions.md`, `wood-id-notation.md`, `annotations.md`, wjj `project-imports.md`.
- [x] **Model-level import** implemented (§11, done): `importPublics` without `describe()` side effect — origin at `JsonType` level, `JsonModelCloner`, `imports` on `JsonModel`, lookup split `getJsonClass` (own-only) / `getDeepClass`.
- [ ] **Artifact generation (model-first → code-first)**: descriptor→`JsonModel` converter and descriptor→POJO codegen (`src-gen/`) are still missing; the opposite direction code-first (`newJsonReflect` → `describe()` → model.json) is implemented. Concept with bundle `mode` flag and roundtrip invariant see wjj `docs/concepts/artifact-generation.md`.

## 10. Implementation status (develop, not committed)

- **Visibility at descriptor level**: `JsonTypeDescriptor.visibility` (null = PROTECTED default, only explicit PUBLIC is written into the description file), meta-model field in `JsonModelDescriptorDefinition` (`visibility` as enum `JsonTypeVisibility`, incl. `getByName` on the enum for the parser), propagation via `JsonClass/JsonInterface.describeHead`.
- **ID at birth, editor (jce)**: `EditTree.addChild` calls `assignBirthWoodIds` after type assignment and before `registerWoodLinks` — a PUBLIC object without an ID gets `max(numeric ids in linking set) + 1`.
- **ID at birth, writer (jc)**: `ObjectWriteWalker.writeObjectProf` writes `_woodObjectId` also for owned/containment children when the type is PUBLIC (INLINE stays explicitly identity-less; PREFIXED writes the prefix also for PUBLIC containment). The record is created at the latest via `DefinitionsContext.getOrCreate`.
- **Validator (jce)**: `PublicTypeWoodIdValidator` with code `model.woodId.missingOnPublicType` (ERROR), registered in `CoreEditValidatorContributor`.
- **Model imports (jc, §11):** clone-at-import at model level (`JsonModelCloner`); `imports` provenance on `JsonModel`, written into the descriptor by `describe()`. Note: set `asPublic()` before the import — the import reads the current visibility of the source model.
- **Tests**: jc `PublicTypeWoodIdNGTest` (8), jce `PublicTypeBirthIdNGTest` (5), jc `ModelImportsNGTest` (6), jc `ModelLevelImportNGTest` (6), jc `ExternalCloneNGTest` (3), jce `ExternalTypeEmbeddingNGTest` (2). Suites: jc 282/282, jce 297/297, wjj 313/313 (1 env-skip).

## 11. External types — clone-at-import (model level), origin key OWN / EXTERNAL / DEEP_EXTERNAL

**Architecture decision:** **clone-at-import at model level** (earlier variants — live-runtime fallback with ghost views and descriptor-level clone — were rejected, see git history): `importPublics(A)` is a **pure model operation** and deep-clones A's PUBLIC types once into B's `classes` — without generating a descriptor. Only an explicit `describe()`/`generateDescription` builds the description including the clones. Afterwards A is irrelevant — B's model.json contains the clones and is self-contained (snapshot semantics like a Maven artifact). The `imports` field remains serialized as pure provenance ("came from modelA"); a missing A at runtime is no unresolved case, because nothing is read from A at runtime.

**Origin key** (replaces the boolean `external` on `JsonTypeDescriptor`): `JsonTypeOrigin { OWN, EXTERNAL, DEEP_EXTERNAL }`, serialized as a string, default OWN (null) is not written. `JsonTypeOrigin` and `JsonTypeVisibility` implement `JsonEnumTemplate` (VALUES, name/literal, `getByName`/`getLiteralToName`) analogous to `JsonNodeType`; registered in the meta-model definition via `newJsonEnumByName(X.class, X.VALUES)`.

| Origin | Meaning | Rules in B |
|---|---|---|
| `OWN` | own type of the model (default) | normal: buildable, PUBLIC rules (birth id etc.) apply |
| `EXTERNAL` | clone of a type that was **PUBLIC** in A (direct import or PUBLIC in the transitive closure) | structure visible; **never buildable** (builder ban), no birth id, no missing-id error, embedding warning; **not re-exportable** |
| `DEEP_EXTERNAL` | clone of a type that came along (transitive closure of an EXTERNAL type) but was **PROTECTED** in A (e.g. Basistein in Tarif's fields) | purely structural: never buildable, not re-exportable, not offered in the editor as a field type for own classes |

**Import mode:** `importPublics(A)` = `importPublics(A, ImportMode.SURFACE_ONLY)` — **SURFACE_ONLY is the default**: fields whose type would be DEEP_EXTERNAL (PROTECTED in the source) and that the target does not already host are cut, and the type is not cloned at all (`JsonModelCloner.isCuttable`). `ImportMode.FULL` clones the full transitive closure. Fields pointing to types the target already hosts (own or EXTERNAL from another import) are kept in both modes and remap to the hosted entry.

**Cleanup after FULL import:** `JsonModel.cleanUpExternals()` (before `describe()`) retroactively removes the entire DEEP_EXTERNAL closure: all fields/ctor params/parent/implementors pointing to DEEP_EXTERNAL are cut, then the DEEP_EXTERNAL types themselves are removed from `classes`/`interfaces` (`JsonModelCloner.cleanUpExternals`). EXTERNAL entries remain. Thus the same import can be FULL (full structure) or, after cleanup, SURFACE_ONLY-equivalent.

**Clone rules:** `importPublics(A)` deep-clones A's own PUBLIC types **plus the transitive closure of their field types** (fields, ctor params, annotations, parent) into B's `classes`; `describe()` carries them into the descriptor via `describeHead.withOrigin`.

1. **Origin overrides visibility:** a clone always gets `visibility=PROTECTED` — never PUBLIC. Thus B encapsulates A, and C (importing B) does not know A: A's types are at most DEEP_EXTERNAL in C (closure), never re-exportable. (`originOf` reads the source's visibility: OWN+PUBLIC → EXTERNAL, else DEEP_EXTERNAL.)
2. **Already hosted classes are accepted, never over-cloned:** if a type is already present in the target (own **or** EXTERNAL from another import), the existing entry is taken (`remapType`/`cloneClassDeep`: target first, then cache). Re-export protection: `importPublics` clones only top-level types with origin `OWN` — clones (EXTERNAL/DEEP_EXTERNAL) are not passed on.

**What remains:**
- **Build ban**: `BuilderService.buildObject/buildList/buildValue` refuse `origin != OWN` (always a hard error, `externalTypeException` regardless of `throwClassEx`) — B never builds Tarif; phase 2 hangs the finished A instance from the id→object map (`_woodLink: "a::id"`).
- **PUBLIC rules do not apply to EXTERNAL/DEEP_EXTERNAL** (review fix F2/F3): `EditTree.assignBirthWoodIds` and `PublicTypeWoodIdValidator` exclude `origin != OWN`, likewise link stubs (`isLinkReference`).
- **Editor (F6, done)**: `ExternalTypeEmbeddingValidator` (jce, code `model.externalType.embedded`, WARNING) checks `origin != OWN`. wjj renders EXTERNAL/DEEP_EXTERNAL type entries in the model view with the **link turquoise** (`JsonJackTreeCellRenderer`: `hasExternalOrigin` + link color as special, last priority after status); advisor (`HardEditAdvisor.addChildProposalForField`): DEEP_EXTERNAL fields are not offered at all, EXTERNAL only as reference/link stub. Instance view: link stubs are already turquoise, nothing extra needed. Tests: jce `HardEditAdvisorExternalNGTest`, wjj `F6OriginRenderNGTest`.
- **Drift note**: clones are snapshots — if A changes later, B does not see it. Accepted for build-time models; provenance via `imports`, comparison via reroll/diff.
- **Two views consistent** (§5): in B, EXTERNAL types are clones with structure; instances come exclusively via link from A's already deserialized inventory (id→object map).

**Implementation (done):** the deep clone runs at **model level**: `JsonModel.importPublics` records `imports` on the model and `JsonModelCloner.importPublicTypes` deep-clones into `classes` (origin on `JsonType`/`JsonClass`/`JsonInterface`, `describeHead`/`describeHeadInterface` carry `withOrigin` into the descriptor). `importPublics` generates **no** descriptor (`peekDescriptor()` stays null); only `describe()`/`generateDescription` builds the description incl. clones + `imports`. Lookup split: `getJsonClass`/`getJsonInter`/`getEndsWith` own-only (external clones → null), `getDeepClass`/`getDeepInter` unfiltered. Guard at both levels: `JsonClass.construct` (model) and `BuilderService.buildObject/buildList/buildValue` (descriptor, at method start, always a hard error) refuse external clones. jce guards (`assignBirthWoodIds`, `PublicTypeWoodIdValidator`, `ExternalTypeEmbeddingValidator`) read `JsonTypeOrigin.isExternal(descriptor.getOrigin())`. Tests: `ModelImportsNGTest` (6), `ModelLevelImportNGTest` (6: no describe side effect, late model edits visible, lookup split, field remapping, construct guard, provenance), `ExternalCloneNGTest` (3). Suites: jc 282/282, jce 297/297, wjj 313/313 (1 env-skip). **Known limitation:** `JsonMap` types are not cloned on import yet (`IllegalArgumentException` in `JsonModelCloner`).

### 11.1 Design: import is a pure model operation (no description side effect)

**Rule:** `importPublics` is a **pure model operation** (`addClass(PUBLIC.deepCopy())` at `classes` level) — it generates **no** descriptor. A description arises only when the user explicitly calls `describe()`/`generateDescription`; then all model changes (including later `addField`s) land in the description, there is no freeze at import time.

**Step 1 — lift origin to the model level:** `JsonTypeOrigin origin` as a field on `JsonType` (interface methods `getOrigin`/`setOrigin`), implemented in `JsonClass` and `JsonInter` (default `null` = OWN, not serialized). `JsonClass.describeHead` copies it into the descriptor via `.withOrigin(getOrigin())`, analogous to `withVisibility(...)` — the meta-model needs no change (the `origin` field already exists there). Thus the clone carries its origin at model level and `describe()` writes/reads it consistently.

**Step 2 — cycle-safe deep cloner for model classes:** new class (e.g. `JsonModelCloner` in `model/item`): `cloneClassDeep(JsonClass src, Map<String,JsonClass> cache)` — copies fields/ctor params (their `JsonType` references are remapped via the cache/map cName→clone to the clones), annotations, parent, implementors, visibility; the builder reference is carried along (for permittedValues), but `JsonClass.construct` refuses external clones — they are never built. Cycle-safe via cache before recursion. `JsonItemCloner` (io/convertservice) clones items, not model classes — different layer, not reusable.

**Step 3 — `imports` on `JsonModel`:** field `List<String> imports` + `addImport` on `JsonModel` (provenance); `describe()` writes it via `context.setImports(imports)` into the descriptor. The descriptor keeps `setImports` only for file parsing (roundtrip); the source of truth is the model.

**Step 4 — `importPublics` without `describe()`:**
```java
public JsonModel importPublics(JsonModel other) {
    addImport(other.getmName());
    for (JsonClass t : other.getClassesList()) {          // only origin == OWN, only PUBLIC
        if (t.getOrigin() == null && JsonTypeVisibility.isPublic(t.getVisibility())
                && !classes.containsKey(t.getcName())) { // shadowing
            cloneDeepIntoThis(other, t, JsonTypeOrigin.EXTERNAL);
        }
    }
    return this;                                          // no getOrCreateDescriptor()!
}
```
`cloneDeepIntoThis` registers the clone in `classes` and clones the transitive closure of the field types along (PUBLIC in A → EXTERNAL, PROTECTED in A → DEEP_EXTERNAL). Re-export protection remains: only `origin == OWN` is pulled from A.

**Consequences / new obligations:**
- **Lookup split:** since clones sit in `classes`, `getJsonClass`/`getJsonInter`/`getEndsWith` filter on `origin == OWN` (own-only), `getDeepClass`/`getDeepInter` also deliver EXTERNAL/DEEP_EXTERNAL (writer `_woodLink` resolution, jce type assignment). All `getJsonClass` callers are audited so no path builds external types.
- **Two-stage builder ban:** after `describe()`, the existing descriptor guard (`BuilderService`, origin != OWN) fires with a good message; before `describe()` (pure runtime path via `classes`) the own-only filter applies — `getJsonClass` returns `null`, the build fails as "unknown type". Acceptable, but the error message is less precise.
- **`describe()` automatically includes clones:** clones sit in `classes`, `describeHead` carries `origin` into the descriptor, `describeDependencies` sees `isDescribed() == true` — no special case needed anymore in `JsonClass`/`JsonMap` (no longer needed there, see cleanup). jce/wjj consume the descriptor unchanged — **no changes needed in jce/wjj**, all guards keep reading descriptor origin.
- **Freeze problem solved:** `describe()` runs only on explicit call and sees all model changes. (The descriptor cache itself remains — accepted for build-time models; optional `describe(boolean force)`/invalidation can be added later.)

**UI/Swing layer (wjj) checked (independent of the import mechanism):** the `DefaultMutableTreeNode` wraps the live `EditNode` instance (`JackTreeModel.buildSubtree`: `new DefaultMutableTreeNode(editNode)`), no copy in the add path; the birth id lands during `cmd.execute`, wjj applies the `CommandResult` afterwards — Swing sees the ID immediately; undo/redo stable via snapshot. All wjj consumers read `getObjektId()` live.

## References (research, 2025–2026) — model composition / megamodeling / reuse

- "Megamodeling in a Broad Sense" (ACM/IEEE MODELS 2026): https://dl.acm.org/doi/10.1145/3837062.3839062
- "Towards Model Product Lines: Composition of EMF Models" (MODELS 2024): https://dl.acm.org/doi/10.1145/3652620.3688345
- "Model projection relative to submetamodeling dimensions" (HAL 2025): https://hal.science/hal-04160281v1/document
- "Fragmenta: A theory of fragmentation for MDE": https://researchgate.net/publication/308569224_Fragmenta_A_theory_of_fragmentation_for_MDE
- "EMF Splitter: A Structured Approach to EMF Modularity" (XM 2014): https://ceur-ws.org/Vol-1239/xm14_submission_3.pdf
- "EMF-Kaizen: an intelligent assistant for domain-specific modelling and meta-modelling" (JOT 2026): https://www.jot.fm/issues/issue_2026_03/a8.pdf
