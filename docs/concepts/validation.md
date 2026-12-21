# Concept: Validation — pluggable validators for models, model descriptions and edit trees (jc/jce/wjj)

**Status:** the API exists in code (see §2) — this concept documents it, adds the missing
descriptor-level lane (Lane C, §4) and the domain-validator rules (Tarif/Produkt, §6).
EMF analogon: `EValidator` + `EValidator.Registry` with custom registrations.

**Affected projects:** `jsonCasted` (model validation, descriptor validation), `jsonCasted_edit`
(edit-tree validation), `WoodJsonJack` (marker rendering).

---

## 1. Problem / starting point

Validation currently exists at three levels, but only two of them have a pluggable API:

1. **Code-first model** (`JsonModel`, built from `*Definition` classes) — validated by the jc
   `ValidationRunner` (diagnostics, contributor-based). Works, but field `kind` is only partially
   checked (REFERENCE rules, §5); `DEFINITIONAL` is unchecked.
2. **Edit tree in wjj** (instance files *and* `*_model.json` files — the latter validated against
   the meta-model `JsonModelDescriptorDefinition`) — validated by the jce `EditValidationRunner`
   (diagnostics, contributor-based), markers rendered by wjj `ValidationMarkerBridge`.
3. **Model description as an object** (`JsonModelDescriptor` loaded from a `*_model.json` file,
   e.g. server-side or in a bundle) — only the exception-based structural `validate()`
   (`JsonModelDescriptor`/`JsonTypeDescriptor`/`JsonFieldDescriptor.validate()`), no diagnostic
   layer, no contributor API, no `kind` checks.

Missing today: a **concept** for custom/domain validators (e.g. Tarif/Produkt business rules on
wjj-editable modelings) and a **descriptor-level runner** so file-based model descriptions get the
same diagnostic treatment as code-first models.

## 2. Existing API — honored, not reinvented

### 2.1 jc model validation (`de.jare.jsoncasted.validation.model`)

- `ValidationRunner` — `new ValidationRunner().addContributor(c).validate(model)`;
  constructor pre-registers `CoreValidatorContributor` + `ReflectionValidatorContributor`.
- `ValidatorContributor` (interface, `contribute(ValidatorRegistry)`), `ValidatorRegistry`,
  `ValidationContext`, `ValidationResult<ValidationDiagnostic>`, core `Diagnostic`/`Severity`.
- Entry point: `JsonItemDefinition.validate()` (`JsonItemDefinition.java:81`).
- Core (structural) validators: `DuplicateClassNameValidator`, `EmptyTypeNameValidator`,
  `EmptyFieldNameValidator`, `FieldTypeMissingValidator`, `ReferenceFieldMissingTypeValidator`,
  `UnregisteredReferenceTypeValidator`, definitions validators.
- Reflection (POJO wiring) validators: `GetterSetterValidator`, `ConstructorArityValidator`,
  `CollectionTypeMatchValidator` — apply only to reflective types (`ReflectionService.resolveSingular`),
  and are kind-orthogonal (they check names/arity/collection shape, not `FieldKind`).

### 2.2 jce edit-tree validation (`de.jare.jsoncasted.editor.core.validation`)

- `EditValidationRunner` — `addContributor` / `removeContributor` / `clearContributors`,
  `validate(EditTree, JsonModelDescriptor)`, `validateSingleNode`, `validateSubtree`;
  constructor pre-registers `CoreEditValidatorContributor`.
- Node/tree validators: `WoodLinkValidator` (dangling links, duplicate ids), `EditNodeRequiredFieldsValidator`,
  `EditTreeModelConsistencyValidator`, `AllowedTypeKeysValidator`, `EditStringAnnotationValidator`,
  `ExternalTypeEmbeddingValidator`, `PublicTypeWoodIdValidator`, `SortableListValidator`, …
- wjj: `ValidationMarkerBridge` runs the runner and renders the markers in the swing trees.
- A `*_model.json` opened in wjj is an EditTree whose adopted model is the **meta-model**, so model
  files are already structurally validated against `JsonModelDescriptorDefinition` — custom
  semantic validators for model files plug in here via `addContributor`.

### 2.3 jc descriptor validation (structural only, exceptions)

`JsonModelDescriptor.validate()` (+ `JsonTypeDescriptor`/`JsonFieldDescriptor.validate()`): blank
names, map-key == typeName, ctor-param must not have a setter, getter without setter, ctor/field
flag consistency — throws `IllegalStateException`. No `kind` checks. Called e.g. from wjj
`BundleDuplicateDialog`. This stays as the **hard gate**; it does not produce diagnostics.

## 3. Design principles

1. **One wiring, three lanes.** Contributor → registry → runner → `ValidationResult<Diagnostic>`
   is the single pattern (EMF-like). We do not invent a second one.
2. **Core rules live in jc; domain rules live in the domain definition.** Structural rules
   (names, kinds, wiring, descriptor consistency) ship with jc's core contributors. Business rules
   (Tarif/Produkt) are registered by the owning definition (e.g. a musterrk `*Definition`)
   via `addContributor` — jc itself stays generic.
3. **File-based == code-first.** A bundle running from a `*_model.json` must be validatable
   server-side with the same diagnostics as a code-first model → Lane C below.
4. **wjj shows both.** Instance trees via Lane B; model files via Lane B (structure vs meta-model)
   plus domain contributors; markers via the existing `ValidationMarkerBridge`.

## 4. The lanes

| Lane | Target object | Runner | Status |
|------|---------------|--------|--------|
| A | `JsonModel` (code-first) | jc `ValidationRunner` | exists (§2.1) |
| B | `EditTree` (wjj files, incl. `*_model.json` vs meta-model) | jce `EditValidationRunner` | exists (§2.2) |
| C | `JsonModelDescriptor` (file-based, server-side) | jc `DescriptorValidationRunner` (`de.jare.jsoncasted.validation.descriptor`) | **implemented** — §8 |

Lane C mirrors Lane A's API: `DescriptorValidationRunner` with
`addContributor(DescriptorValidatorContributor)`, validators for
`JsonModelDescriptor` / `JsonTypeDescriptor` / `JsonFieldDescriptor`, results as
`ValidationResult<ValidationDiagnostic>` — reusing the existing core `Diagnostic`/`Severity`
types. The exception-based `validate()` remains as the hard gate for boot-critical invariants.

## 5. Field-kind rules (the gaps found, verified in code)

Currently checked (jc, `fielddefault`): REFERENCE must declare a type (ERROR), REFERENCE target
must be registered in the model incl. imported clones (WARNING), non-ATTRIBUTE/non-REFERENCE
must declare a type (ERROR).

**Not checked today — proposed core rules (Lane A and Lane C):**

- `DEFINITIONAL` only with a non-primitive, non-box target/element type (else ERROR) — a single
  object field may be definitional (meta-model precedent: the `mappingAllFields` note), so only
  the primitive case is an error, not the non-collection case
- `REFERENCE` not on primitive/box target types (else ERROR)
- `ATTRIBUTE` not on complex (non-primitive, non-box) types (else WARNING)
- `kind == null` on a model field → ERROR (`field.kind.missing`); on a descriptor loaded from
  a legacy file (no `kind` persisted) `kind == null` is legal and means "default" (INFO at most)
- POJO wiring (Lane A, reflective only): getter/setter must exist, ctor arity must match,
  collectionType must match the POJO member — already implemented; extend with kind-cross rules
  (e.g. REFERENCE field as ctor param without setter → ERROR)

## 6. Domain validators (Tarif/Produkt example)

A domain definition (e.g. `de.jare.musterrk…` definitions) registers its business validators:

```java
ValidationRunner runner = new ValidationRunner()
        .addContributor(new TarifValidatorContributor());   // domain, lives in the domain lib — not in jc
runner.validate(model);                                  // Lane A, code-first

DescriptorValidationRunner dRunner = new DescriptorValidationRunner()
        .addContributor(new TarifDescriptorValidatorContributor());
dRunner.validate(descriptor);                           // Lane C, file-based bundle
```

In wjj the same rules surface as markers: editing a Tarif instance → Lane B with the bundle's
descriptor; editing the Tarif `*_model.json` → Lane B against the meta-model for structure, plus
the domain contributors for semantics.

## 7. Decision: no generated POJO validators

Rejected: deriving/generating validator code into the POJOs from the descriptor validators.
Validation at the modeling level (Lanes B/C) is the measure — the same rules are not duplicated
onto the deserialized objects. EMF behaves the same way (constraints are not regenerated into
instance `validate()` methods; only the Ecore meta-model itself is special-cased — our analogon
is the meta-model `JsonModelDescriptorDefinition`, which wjj validates model files against).
Instance-level checks against the model still happen in the parser/builder as before.
Consequence: no `VALIDATOR` template kind in `generator-as-model`; Lane A delegates to Lane C
(`describe()` + descriptor validation) and keeps only the reflection-wiring validators, which
can only run code-first because they need the `Class` object.

## 8. Status / open items / TODO

- [x] Lane C in jc: `DescriptorValidationRunner`, `DescriptorValidatorContributor`,
      `DescriptorValidatorRegistry`, `DescriptorValidationContext`, `DescriptorValidationDiagnostic`,
      validator interfaces (model/type/field) in `de.jare.jsoncasted.validation.descriptor`;
      core rules in `...descriptor.descdefault` (`CoreDescriptorValidatorContributor`): blank names,
      key/typeName consistency, ctor/setter consistency, unregistered field type, field kind rules
      (legacy `kind == null` → INFO), repo tree consistency (package-tree.md C4).
      Tests: `DescriptorValidationNGTest` (11 cases incl. custom contributor plug-in).
- [x] Kind rule set in `CoreValidatorContributor` (Lane A) per §5 — `FieldKindConsistencyValidator`,
      tests `FieldKindValidatorNGTest`.
- [x] jce `JsonTreeConverter.loadDescriptor`: runs Lane C (default `DescriptorValidationRunner`) after
      `normalizeRepoTree()` and stores the result on the descriptor (`JsonModelDescriptor.getLastValidation()`,
      transient); wjj `ValidationMarkerBridge.validateTree` merges these diagnostics into the markers,
      anchored on the matching type/field node (model-level on the root).
- [x] Model-error state (load rail): `EditTree.modelError` is set on every model load failure —
      `_woodModel` file missing, descriptor unparseable (`loadDescrAndConvertRessourceToEditTree`,
      root also gets `EditStatus.ERROR`), bundle fallback failure and missing model file
      (`adoptBundleModelOfEnclosingBundle`), propagated to sub resources (`adoptBundleModelFromMain`);
      cleared on successful adopt. Parse modes are three (`ParseMode`): WITHOUT_SEMANTICS
      ("ohne parsen"), SOFT_PARSE, HARD_PARSE. Without a valid descriptor only WITHOUT_SEMANTICS
      is possible — the parser sleeps without a model exactly like in WITHOUT_SEMANTICS
      (`EditTree.java:1719`), so soft and hard parse are both unavailable in the model-error case.
      wjj shows the state: banner `MODEL FEHLER: …` (ModelViewController) and an ERROR marker row
      `model.load.error` on the root (ValidationMarkerBridge). Lane-C ERROR diagnostics stay
      marker-only; the model is still used in that case.
- [ ] RuleSet loading per bundle (Validator-RK, §9): `.woodbundle.json` `"validation"` entries as data
      references — not yet wired.
- [x] **Generation-level rules** (`generation-levels.md` §3, package-tree.md C5) on
      `feature/repo-split-four-levels`: Lane-C structural rules implemented as
      `GeneratorLevelRulesValidator` (default contributor): unknown level-repo key → ERROR, blank
      generator key → ERROR, one generator key serving both an M2 and an M1a repo → ERROR
      (one file, one owner). Key resolution stays enforced at resolver level (`GeneratorSets.require`
      throws on unknown keys); `GeneratorEngine.generate(descriptor, keyResolver)` derives the mode
      from the level repo and tags every artifact (`GenArtifact.mode`) — M1a → MERGE, written by the
      `MergeEngine` three-way merge. Mode/scope match per key is guaranteed by construction: the mode
      is derived from the level repo, not annotated on the generator (Scope enum has
      MODEL/TYPE/PACKAGE/REPO — no STRATEGY/ENUM kinds; REPO + `modeOfRepoKey` covers it). Still open:
      strategy `implements` referencing OWN M2 types only (needs a cross-model view). The level itself
      is structural (repo membership, C5) and needs no rule.

## 9. Decision: Validator-RK — domain validation rules as a JSON rule tree

**Status:** decided in principle (direction only, no detailed design yet). Domain/business rules
(Tarif/Produkt) must ship with a bundle **as data, not as code**, to keep the whitebox principle:
no class loading from JSON, no jar loading in the editor.

**Idea (course, not elaborated):** a rule language as a typed JSON tree, interpreted by a small
engine in jc (the "Validator-RK"): `RuleSet → rules[] → Rule{severity, code, message, scope,
when: Expr}` with expression nodes `And/Or/Not/Compare(path, op, value)/Exists/ForEach` and
JSONLogic-style paths (`fields[].kind`). The engine evaluates a RuleSet against the Lane-C context
(`JsonModelDescriptor`) and emits `DescriptorValidationDiagnostic`s. Bundles reference rule
files declaratively (e.g. `"validation": ["tarif_rules.json"]` in `.woodbundle.json`); in wjj the
rule files are edited like any model JSON (validation, undo, diff, `_woodLink` to model types).
Core structural rules stay compiled-in (`CoreDescriptorValidatorContributor`, always on);
RuleSets are opt-in per bundle. Defaults unchanged when no RuleSet is present.

**Web references (whitebox-suitable "rules as data" approaches):**
- JSONLogic — pure-JSON rule trees, operators as keys, `var` paths into data: https://jsonlogic.com/
  (operations: https://jsonlogic.com/operations.html)
- json-rules-engine — conditions as JSON trees with fact/operator/path, events on match:
  https://github.com/CacheControl/json-rules-engine
- Constraints-as-data / JSON Schema AST interpreted (EMF–JSON bridge exists; same pattern as OCL
  AST interpretation): https://se.jku.at/wp-content/uploads/2021/08/Leveraging_Model_Driven_Technologies_for_JSONArtefacts__The_Shipyard_Case_Study.pdf

Rejected for bundle-sourced rules: text expression languages (MVEL/SpEL/JEXL, Drools DRL) —
arbitrary code execution unless sandboxed (MVEL3 compiles bytecode); Aviator is the
secure-by-default text fallback but stays text. Open questions: rule paths as strings vs.
structured nodes; Lane C (modeling) first, instance rules later.
- [ ] Decide whether the exception-based `JsonModelDescriptor.validate()` stays as hard gate
      alongside Lane C, or is reimplemented on top of it (keep both: gate for boot, diagnostics for UI).
- [ ] wjj: expose `addContributor` on the `ValidationMarkerBridge` runner so domain contributors
      are active while editing model files (Lane B).
- [ ] Concept cross-references: `definitions.md` §Validation (model runner), `validation-markers.md`
      in wjj (markers), `package-tree.md` (descriptor structure Lane C walks).

## References (standards & research, 2025–2026)

- LSP specification — diagnostics, push (`publishDiagnostics`) vs pull (`textDocument/diagnostic`): https://microsoft.github.io/language-server-protocol/specifications/lsp/3.17/specification/
- VS Code Language Server Extension Guide (Problems view): https://code.visualstudio.com/api/language-extensions/language-server-extension-guide
- EMF Validation Framework (Eclipse): https://eclipse.dev/emf/
- OMG OCL specification: https://www.omg.org/spec/OCL/
- "A framework for assessing code generation of constraint DSLs (OCL, Alloy) with LLMs" (2026): https://arxiv.org/abs/2603.05278
