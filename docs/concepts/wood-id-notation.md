# Concept: Wood-Id Notation `<"id">` for Objects and Arrays

**Status**: phases 1-5 implemented on branch `feature/arrWoodId` (jsonCasted 945bd82/4603082/7293625, jsonCasted_edit ded4693, WoodJsonJack cb776e8). Open: edit-side duplicate warning (see ch. 6).
**Affected projects**: `jsonCasted` (parser, writer, conversion), `jsonCasted_edit` (edit nodes, LinkingSet, tree writer), `WoodJsonJack` (collection editor, fields pane).
**See also**: [dependent-models.md](dependent-models.md) — ID assignment at birth for PUBLIC types (editor + writer), phase 2 trusts + validator; the write-side policy here in ch. 5 remains in force.
**Dependencies**: `CastingParser`, `ListParser`, `ObjectParser`, `JsonNode`, `JsonTerms`, `WoodIdFinder`, `JsonObjectConverter`/`JsonNodeConverter`, `WoodElementResolver`, `DefinitionsContext`, `JsonFieldTypeNote`, `EditNodePropertyArr`, `EditNodeObject`, `EditLinkingSet`, `JsonTreeConverter`, `EditTreeWriter`, `JsonJackCollectionEditorDialog`.

---

## 1. Starting point

### 1.1 What works today

**Cast notation**: `(TypeName){...}` is natively understood by the strict parser
(`CastingParser.parse` in `io/parserservice`). The parser reads the parenthesized expression and
adds a `_class` member to the object — the notation is thus *sugar* on strict-JSON members. Noteworthy:
`CastingParser` currently requires `{` right after the parenthesis; `(Cast)[...]` or `(Cast)<id>{}` are
currently parse errors. `ListParser` allows `(` casts also for array elements, `ObjectParser` at the
value position.

**Wood-id system for objects**: identity and reference live as members on the JSON object:

```
"_woodObjectId": "123456"      // JsonTerms.TERM_WOOD_OBJECT_ID — identity of the original
"_woodLink": "save::123456"    // JsonTerms.TERM_WOOD_LINK       — reference to an id
```

`WoodIdFinder.traverse` registers ids and links **only for objects** (`node.isObject()`);
arrays are only traversed. `JsonNode.getObjectId()`/`getLink()` read from `objectValue`
and fail on arrays. A second occurrence of an id resolves `JsonObjectConverter.findResolvedKey`
to the same instance; links resolve via `WoodResolution`/`WoodProxyResolver`.

**Edit level**: `EditNodeObject` carries `objektId` + `linkTarget` (stub), `EditLinkingSet`
holds objectIdMap/linkMap as `Map<String, EditNodeObject>`. `EditTreeWriter.writeWoodMeta`
writes `_woodObjectId`/`_woodLink` as members, `_woodDefinitions` takes lost
(detached) **objects**. The writer emits the strict form (`_class` member), not
the `(Cast){}` notation.

### 1.2 Why arrays cannot have an id today

Three levels silently assume "identity = JSON object":

1. **JSON syntax**: an array literal `[...]` has no members — there is no place for
   `_woodObjectId`.
2. **Parser**: `JsonNode` knows ids only via the member map of objects;
   `WoodIdFinder` ignores array identities.
3. **Edit level**: `EditNodePropertyArr` is structurally anonymous; id/link sit only on
   `EditNodeObject`; the `EditLinkingSet` maps are fixed to `EditNodeObject`.

The Java intuition "lists are objects too" does not apply here: referenceability is a **model
decision** (things with identity) in the wood system, not a runtime property.

---

## 2. Target state: `<"id">` notation

### 2.1 Grammar

Extension of the cast syntax by an id modifier in **fixed order**: first cast,
then id, then the literal.

```
value    ::= [ cast ] [ id ] literal
           | id                              // bare id = pure reference (stub)
cast     ::= '(' typename ')'
id       ::= '<' idcontent '>'
literal  ::= '{' ... '}' | '[' ... ']' | string | number | bool | null
```

Examples:

```
(Profile)<"56">{ ... }        // cast + id + object
<"56">{ ... }                 // id + object (sugar for the _woodObjectId member)
<"56">[ ... ]                 // id + array  — the decisive novelty
<"56">                       // bare id: pure reference to "this::56"
<"save::56">                  // bare id, cross-resource
```

**Cast before arrays is not intended**: `(Cast)[...]` stays unconsidered. Casts in
lists run today and continue to run via the **elements**: `[(Cast){...}, ...]`.
The element cast would be tedious as a factor for long lists — the topic deliberately remains
an open point (ch. 11), without the grammar allowing it now.

The order is **canonically fixed**: `(Cast)` before `<id>`. The reverse form
`<56>(Profile){}` is not supported (rejected aesthetically, doubles the
parser rules without gain).

### 2.2 Id content

- **Always quoted** is the normal form: `<"56">`.
- **Unquoted** `<56>` is a tolerant fallback and is normalized to `"56"`
  (the parser is tolerant, as with the cast).
- **Local id**: `<"56">` means `this::56` (resp. `providerName::56` after the
  normalization of `getObjectId`).
- **Cross-resource**: `<"save::56">` stays `save::56`.
- Definitions are always local: the id part on the **definition side** may not contain `::`
  (analogous to today's rule in `JsonNode.getObjectId`, which rejects `::` in
  `_woodObjectId` values). Provider prefixes belong on the **reference side**.

### 2.3 Objects: sugar, arrays: first-class

- **Objects**: `<(Cast)?>"56"{...}` is sugar — the parser adds a
  `_woodObjectId` member, like the cast. The member remains the strict-JSON fallback (readable by
  foreign tools, writable by the writer). Nothing changes for objects in the semantics of `WoodIdFinder`,
  `findResolvedKey`, stubs and `_woodDefinitions`.
- **Arrays**: **no envelope, no strict-JSON fallback, not even an intermediate step.**
  The id is first-class on the node: the parser carries it directly on the array `JsonNode`,
  the `WoodIdFinder` registers arrays with identity, the edit level carries it on
  `EditNodePropertyArr`. Consequence (deliberately accepted): files with array ids are not
  strict-JSON-conformant — the same class as `(Cast){}`, no collisions with strict JSON since
  `<` is illegal outside strings.
- **Reference (bare id)**: `<"56">` without a literal is a stub. With an object target it
  expands semantically to `{"_woodLink": "this::56"}`. With a list target a
  link node arises first-class (no member possibility, no envelope).
- **Symmetry**: objects and arrays/lists treat the same notation uniformly.

### 2.4 Shared semantics

Two fields referencing the same id point to **the same instance**. If the
list is edited in one place (element added, removed, reordered), the
list changes in all places — the same live-sharing semantics the object system has today.
In the collection editor this means: all UI nodes holding the shared list are
updated via the LinkingSet (one hit becomes a loop, as with objects).

---

## 3. Rejected alternatives (decision history)

| Alternative | Status | Reason |
|---|---|---|
| Envelope `{"_woodObjectId": "56", "_items": [...]}` | **rejected, also as an intermediate step** | distorts the list field into a polymorphic spot (sometimes `array: [...]`, sometimes `array: {...}`), content migrates under `_items`, aesthetically rejected |
| `array: {"_woodId": 12345}` instead of `array: [...]` | rejected | is the stub case of the envelope; remains only as the **bare** `<"56">` reference form |
| `<56>(Profile){}` order | rejected | one canonical order `(Cast)<id>{` is enough; two orders double the rules |
| Holder class instead of array id (EMF way: references only to typed objects) | deferred, remains the recommendation for models | technically free, but takes away the live sharing of naked lists; this concept delivers referenceability directly |

---

## 4. Implementation jsonCasted (parser + conversion)

1. **New `WoodIdParser`** (analogous to `CastingParser`) in `io/parserservice`: reads
   `<...>`, normalizes the content (quoted/unquoted), returns the id.
2. **Dispatch at all value positions**: `ObjectParser` (value after `:`),
   `ListParser` (element position), `RootParser`. Order fixed: first `(` cast, then
   `<id>`, then literal. `CastingParser` is extended: after `)`, `<id>` may follow
   before `{` is required.
3. **Bare id as a value**: `<"56">` without a literal creates a stub `JsonNode`
   (link reference). For object fields semantically `{"_woodLink": ...}`, for list fields
   first-class on the node.
4. **`JsonNode`**: id field (with getter/setter) for array nodes; `getObjectId()`/
   `getLink()` become serviceable for arrays via the field (objects can continue to take
   the member path — unified source: member has priority, field as fallback, or vice versa to
   be fixed; proposal: member beats field).
5. **`WoodIdFinder`**: also registers arrays with an id in the objectIdMap; bare ids in the
   linkMap. **Duplicate WARNING instead of silent `map.put`** — and retroactively
   also for the **old `_woodObjectId` member form**: the same check, the same
   warning channel, both notations (see 6.).
6. **Conversion**: `JsonObjectConverter`/`JsonNodeConverter.convertArray` must register
   list **instances** as resolution targets; a bare id on an
   `isAsListOrArray()` field resolves to the list instance
   (`WoodElementResolver`/`WoodProxyResolver` need a list path). `findResolvedKey`
   must recognize array nodes with an id as a hit.

## 5. Implementation jsonCasted (writer)

1. **`DefinitionsContext`**: the identity map will in future also key `List` instances.
   **Which** list gets an id is not a writer heuristic but a
   **model decision on the field** (see 5.1): first occurrence of a shareable list
   = definition with id, further occurrences = stub.

### 5.1 Id-assignment policy on the field: `withSameCollection` / `withEqualsCollection`

Two field flags (in `JsonFieldTypeNote`, next to `asList`/`asArray`):

| Flag value | Meaning | Comparison |
|---|---|---|
| **Default: `withSameCollection`** (not set or `true`) | instance sharing is normal behavior (as with objects): the same list instance at N places → first = definition with `<"id">`, further = stubs. Single, unshared occurrences stay plain `[...]` | Java `==` |
| `withEqualsCollection` (`true`) | **component-wise identity**: lists that are component-wise identical get the same id — first the size comparison, then element by element: primitives by value, objects by instance. Always wins over SAME — identical instances are also component-wise identical | size + component-wise |

- **No OFF switch**: non-shared lists get no id and stay plain
  arrays; strict JSON thus remains reachable as long as no list is shared. If
  a field should explicitly never get ids, an OFF would have to be added (open, ch. 11).

- **The basis for EQUALS is component-wise identity** (size comparison first, then element by
  element: primitives by value, objects by instance), not Java `equals()` on model instances — that would
  be fragile. **Implemented in phase 3b.**
- **Semantic consequence of EQUALS is a normalization**: two merely "equal"
  lists merge into ONE shared instance on round-trip — live sharing thus arises
  only after reloading. SAME changes nothing in the instance inventory.
- **Both flags set** (`withEqualsCollection=true`): EQUALS wins (tolerant
  solution); alternatively a model error would be conceivable (open, ch. 11).
- **Pure writer policy**: the read side ignores the flags — `<"id">` in the file always creates
  sharing, no matter how it arose.
- **Model of the model**: the flags are field properties and thus automatically editable in the
  model editor (like `asList`/`asArray` resp. editString).
2. **Output form**: object ids remain members (`_woodObjectId`), array ids are written as
   `<"id">[...]` — there is no strict form for them. The writer emits the notation only where
   it is needed.
3. **Empty shared list**: must not be swallowed by `skippingEmpty`, otherwise
   the stub dangles. The definitions writer must output empty arrays with an id.
4. **Round-trip**: hand-written `<"56">[...]` files must keep the id after load+save
   (definition or stub is preserved, no zombie stubs without a target).

## 6. Duplicate ids: warning (retroactively also for old ids)

- `WoodIdFinder` warns when the same id is defined twice with content (LOG warning plus entry in the LinkingSet,
  so the UI can display it). Not an error (tolerant parser), first hit wins. The check applies to
  both notations — the new `<"id">` form AND the old `_woodObjectId` member form (until now the
  finder silently overwrites via `put`). **Implemented in phase 1.**
- **Edit level open**: `EditLinkingSet.registerObject` must be allowed to overwrite — undo/redo re-registers the
  restored copy under the same key (rebind). A naive first-wins rule breaks the
  undo identity binding (regression in WoodLinkCommandNGTest). An edit-side duplicate warning may therefore
  only check in the import path, not in the mutation; the import can take over the WoodIdFinder warnings from the JsonResource.

## 7. Implementation jsonCasted_edit (edit level)

1. **`EditNodePropertyArr`**: gets `objektId` + `linkTarget` like `EditNodeObject`
   (or the metadata moves to `EditNodeAbstract` — proposal: fields on
   `EditNodeAbstract`, so `EditLinkingSet` becomes uniform).
2. **`EditLinkingSet`**: `Map<String, EditNodeObject>` → `Map<String, EditNodeAbstract>`;
   `registerLinkReference`, `resolveLinkTargets`, `getReferencesTo` widen.
3. **`JsonTreeConverter`**: reads array ids, `buildEditObject`/`buildEditProperty`
   treat bare ids on list fields as a stub reference.
4. **`EditTreeWriter`**: writes `<"id">[...]` resp. bare `<"id">`; `writeWoodMeta`
   generalizes; `_woodDefinitions` also takes detached arrays with an id
   (as elements in the notation).
5. **UI all-round**: all places that use `instanceof EditNodeObject` as a
   "can have id" check must be switched to `EditNodeAbstract` resp. a
   `hasIdentity()` query.

## 8. Implementation WoodJsonJack (UI)

1. **Collection editor**: extend the candidate list with arrays — columns woodId, text,
   JsonType (e.g. `List<X>`). `candidateFits` checks whether the target field is a list of the
   matching type.
2. **Fields pane**: stub display for array references (value column shows the link instead of the
   element list).
3. **Duplicate warning** from ch. 6 made visible in the UI (EditStatus/EditMessage analogous
   to existing warnings).

---

## 9. Risks and deliberate consequences

| Risk | Handling |
|---|---|
| Files with array ids are not strict JSON | deliberately accepted (same class as `(Cast){}`); `<` does not collide with strict JSON |
| Nested arrays are untypable | ids only for typed list fields (`isAsListOrArray` with element JsonClass); naked `[[...]]` get no id |
| Empty shared list | writer outputs empty arrays with id (respect skippingEmpty) |
| Duplicate ids | warning, first wins (ch. 6) |
| Foreign tools (jq, diff, other parsers) | cannot read array ids — deliberate; objects keep the member form as interop fallback |
| Identity assignment "which list is shared" | solved in the model: field policy `withSameCollection`/`withEqualsCollection` (ch. 5.1); remaining task is the DefinitionsContext implementation |
| EQUALS merges "equal" lists into one instance on round-trip | deliberate normalization; those who want fidelity take SAME |

## 10. Plan (vibe coding) and effort estimate

Working mode: **one phase = one coding session** — implement, TestNG suite green,
commit (commit messages in English), continue. Each phase touches only its project;
do not mix before/after. Total effort: **approx. 4–6 working days, around 5 sessions**.

### Phase 1 — parser notation (jsonCasted) — approx. 1 day

**Goal**: `<"id">` before `{` and `[`, bare `<"id">` as stub, id normalization,
duplicate warning for new AND old id forms.

- Files: `CastingParser` (combine cast+id, allow `<id>` after `)`),
  new `WoodIdParser` (analogous to `CastingParser`), `ObjectParser`/`ListParser`/`RootParser`
  (dispatch at all value positions, order cast→id), `JsonNode` (id and
  link field on the node, arrays serviceable), `WoodIdFinder` (array registration,
  duplicate warning instead of silent `put`), `LinkingSet` (warning intake).
- Tests (TestNG): `(Profile)<"56">{...}` → `_class` + `_woodObjectId` member;
  `<"56">{...}` / `<"56">[...]` / bare `<"56">` on object and list fields;
  quoted vs unquoted; `<"save::56">` cross-resource; `::` on the definition side →
  ParseException; duplicate id new form + old member form → warning, first wins.
- **Done**: suite green; round-trip node ↔ text keeps the id.

### Phase 2 — conversion (jsonCasted) — approx. 1 day

**Goal**: shared lists become shared Java instances.

- Files: `JsonObjectConverter`/`JsonNodeConverter` (`convertArray`), `WoodElementResolver`,
  `WoodProxyResolver` (list path), `findResolvedKey` (array nodes with id as a hit).
- Tests: two fields with the same id → the same `List` instance (prove live sharing
  on the Java level); bare id on an `isAsListOrArray()` field resolves.
- **Done**: deserialization produces real instance sharing.

### Phase 3 — writer + field policy (jsonCasted) — approx. 1–2 days (biggest chunk)

**Goal**: DefinitionsContext assigns list ids according to the model policy, the writer emits
the notation.

- Files: `JsonFieldTypeNote` (`withSameCollection`, default `true`;
  `withEqualsCollection`, default `false`, wins), `DefinitionsContext` /
  `ObjectWriteWalker` (key list instances, first occurrence = definition, further =
  stub; output empty shared list despite `skippingEmpty`), writer output `<"id">[...]`.
- EQUALS comparison basis: **serialized projection**, not Java `equals()`.
- Tests (round-trip file → object → file): SAME — shared instance → 1 definition +
  stub; EQUALS — two "equal" lists merge; a single list stays plain
  `[...]`; hand-written notation survives saving (no zombie stubs).
- **Done**: round-trip lossless under both policies; rebuild the jc build (`jc_build`) so
  phases 4/5 can run against it.

### Phase 4 — edit level (jsonCasted_edit) — approx. 1 day

**Goal**: the edit tree carries array identity, the writer gives it back.

- Files: `EditNodeAbstract` (objektId/linkTarget resp. `hasIdentity()`),
  `EditLinkingSet` (map widening `EditNodeObject` → `EditNodeAbstract`;
  registerLinkReference/resolveLinkTargets/getReferencesTo), `JsonTreeConverter`
  (array ids and bare stubs on list fields), `EditTreeWriter` (`<"id">[...]`, bare
  `<"id">`; `_woodDefinitions` takes arrays), switch all `instanceof EditNodeObject`
  identity checks.
- Tests: analogous to `SoftParseNGTest` — load/save with array ids; duplicate warning
  in the LinkingSet; detached array in `_woodDefinitions`.
- **Done**: edit round-trip preserves id and stub relationships.

### Phase 5 — UI (WoodJsonJack) — approx. 0.5–1 day

**Goal**: arrays are selectable in the collection editor, stubs visible.

- Files: `JsonJackCollectionEditorDialog` (array candidates: woodId, text,
  JsonType `List<X>`; `candidateFits` on list fields), `JsonJackFieldTableModel` /
  `WoodWindow` (stub display in the value column), warning display (EditStatus/
  EditMessage) for duplicate ids.
- Tests: headless-testable parts (table model, candidate filter); dialog layout and
  interaction as usual via interactive user test.
- **Done**: user tests live sharing in the editor.

### Cross-cutting

- **Order fixed**: 1–3 jsonCasted, 4 jsonCasted_edit, 5 WoodJsonJack.
- After phase 3, update the jsonCasted build (`jc_build`) before building jsonCasted_edit/
  WoodJsonJack — otherwise 4/5 run against the old state.
- Riskiest spot: EQUALS in phase 3 (comparison basis serialized projection,
  duplicate semantics "first wins"). Under time pressure: phase 3 initially only SAME
  (default policy), EQUALS as 3b afterwards — SAME alone makes the feature usable.

## 11. JsonWoodIdLevel (writer dial, analogous to JsonCastingLevel)

Just as `JsonCastingLevel` controls when the writer writes cast notation, `JsonWoodIdLevel`
(`de.jare.jsoncasted.io.JsonWoodIdLevel`) controls when and in which form
wood ids are written. It hangs on the `JsonItemDefinition`
(`getWoodIdLevel()`, default `NECESSARY`) and travels through the walkers via the `DefinitionsContext` —
the internal threading runs via the context instead of walker parameters because every walker holds the
context anyway.

| Level | Lists (`with(Same|Equals)Collection`) | Object identities |
|---|---|---|
| `NEVER(0)` | policy is **ignored**: no `<>`, every list inline (multiple reference = duplicate) | untouched: `_woodObjectId` member + `_woodLink` (strict-JSON fallback, references would break otherwise) |
| `NECESSARY(5)` (default) | shared list = `<"id">[...]` definition + bare `<"id">` reference | definition with `_woodObjectId` member, reference as `_woodLink` stub (`self::N`) |
| `PREFIXED(7)` | like `NECESSARY` | definition with `(Cast)<"id">` prefix (without member), reference **bare** `<"id">` instead of stub |

Details:

- `NEVER` applies **before** occurrence counting in the `ObjectCircleScannerWalker`:
  simply no occurrences are noted — the field annotations stay untouched but have no effect.
- `PREFIXED` writes the prefix between cast and `{` (grammar
  `(Cast)<"id">{`): `WriteStrategy.writeStartObject` has an additional
  `woodIdPrefix` overload for this, `PrintStrategy` implements it, all other
  strategies inherit the delegating default method (dry run still writes nothing).
- Bare references only for **local** identity (`isLocalRepositoryKey`: no
  record key or generated `self::N`) — cross-resource keys (`save::56` etc.)
  keep the `_woodLink` member form, they address another resource.
- The item writer (`JsonItemWriter`/`ItemWriteWalker`, woodKey mechanics) is deliberately
  **not** covered; the level applies to the object writer.
- Open extension: a fourth level `ALWAYS` (ids also on a single
  occurrence) could be attached to `scanObject`/`writeListAsSharedReference`,
  not yet provided.

## 12. Open points

- `(Cast)[...]` before arrays: deliberately **not intended** — casts in lists run via
  the elements (`[(Cast){...}, ...]`, today's behavior). For long lists a
  list cast would be a comfort; remains open, the grammar does not allow it.
- Both field flags set (`withSameCollection` + `withEqualsCollection`):
  EQUALS wins; alternatively a model error. Since the default is already SAME, the open
  question remains whether a field needs an **OFF** (never id assignment) — not
  yet provided, since unshared lists stay plain anyway.
- Member form on objects: does the `_woodObjectId` member have priority over the `<id>` field on
  the node when both are present? (Proposal: member wins.)
- Warning channel: is LOG enough, or an entry in the LinkingSet for the UI? (Proposal: both.)
- Merge strategy: branch features (feature/woodIdNotation) or put them on the running
  FieldsPane branch.

---

*Concept discussed and decided on 2026-10-15 (call: arrays with id, notation,
envelope rejection, id quoting, duplicate warning incl. retrofit for old ids).*
