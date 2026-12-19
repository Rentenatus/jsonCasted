# Repositories Concept: Restricting JsonRepo Contents via @allowedTypeKeys

**Status**: decided; implementation on branch `feature/repo-allowed-type-keys`
(jsonCasted, jsonCasted_edit, WoodJsonJack).
**See also**: [dependent-models.md](dependent-models.md) — type visibility PUBLIC/PROTECTED and export/import between models (repo level vs. model level).

## Starting point

`JsonRepoModel.getOrCreateRepo()` (jsonCasted, `model/JsonRepoModel.java`) describes the
repository class as **one** unrestricted object class:

- `contents`: LIST of `Object` (the root interface, `JsonUnknown("Object")`),
  `makeAsDefinitional()` — the polymorphic entries land here, e.g. 666
  Calculator implementations behind stable type keys,
- `subRepos`: LIST of `JsonRepo` (self-referential),
- `repoName`: String.

The repository pattern (DDD, aggregate persistence) is deliberately NOT wanted.
Required: per instance, restrict which implementations may appear in
`contents` (e.g. only `Calculator22` and `Calculator42`) — and that
**at the modeling level**, without changing the class.

Rejected alternatives (discussion in the minutes):

- `asRestrictable()` flag on the JsonField — unnecessary, the annotation declaration is the marker.
- Meta-field on the array — JSON arrays cannot carry meta fields.
- `(Calculator22|Calculator42)[...]` as a cast extension — parse error today,
  grammar change + union-cast semantics; deliberately not chosen.
- `_allowedTypeKeys` with underscore — the `_` namespace is structural
  metadata (`_class`, `_wood*`, filtered by `isMetadataKey`), invisible in the editor;
  annotations are `@`-keys per concept.

## Decision

An **object-level annotation** `allowedTypeKeys`, declared on the JsonRepo type:

```java
// JsonRepoModel.getOrCreateRepo()
repo = newJsonReflectIndividually(JsonRepo.class, "JsonRepo");
repo.addCParam("repoName", getJsonClass("String"));
JsonField contents = repo.addField("contents", asObject, LIST).makeAsDefinitional();
// ONLY the field-level form is declared for JsonRepo: "@allowedTypeKeys:contents",
// anchored at the contents field node. A bare object-level "@allowedTypeKeys" stays undeclared (WARNING).
contents.addAnnotation(JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS);
repo.addField("subRepos", repo, LIST).makeAsDefinitional();
```

`JsonRepo.java` (the Java bean) stays untouched — annotations have no
Java mapping, the builder remains `@`-blind (annotations concept, decisions 1/3).

The modeling carries the restriction in the instance (field level, composite key quoted):

```json
{
  "_class": "JsonRepo",
  "repoName": "calcs",
  "@allowedTypeKeys:contents": ["Calculator22", "Calculator42"],
  "contents": [ {"_class": "Calculator22", "...": "..."}, {"_woodLink": "calc::42"} ]
}
```

## Applicability rule

Two forms, **field level beats object level**:

1. **Field level** (composite key, target anchored directly at the field node) — applies to exactly this array field,
   regardless of the element type. **Declared for JsonRepo** (see above):

   ```json
   { "_class": "JsonRepo", "repoName": "calcs",
     "@allowedTypeKeys:contents": ["Calculator22", "Calculator42"],
     "contents": [ ... ] }
   ```

2. **Object level** (generic, for types that declare the annotation on the type) — acts on the
   array fields of the annotated object whose **element type is the root interface `Object`** — for
   `JsonRepo` thus on `contents`, not on `subRepos` (element type `JsonRepo`). **Not declared for JsonRepo**
   — there the bare object-level form stays undeclared (WARNING).

   ```json
   { "_class": "JsonRepo", "repoName": "calcs",
     "@allowedTypeKeys": ["Calculator22", "Calculator42"],
     "contents": [ ... ] }
   ```

An annotation can **never be an array element**: JSON arrays contain only values (no key-value pairs), and
`@` children of a property node are, per the annotations concept (decision 6), not collection elements.

## jce: the annotation as edit information (hard parse mode)

The storage remains the annotation itself (`EditNodeAnnotation` is the
serialization and edit form, the writer writes `"@" + name` back). The
edit information is **derived, never duplicated** — no drift, undo/redo
included:

1. `AnnotationKeys.ALLOWED_TYPE_KEYS = "allowedTypeKeys"` — naming convention
   instead of a dedicated flag.
2. `EditNodeObject.getAnnotationValues(String)` — reads the string lines of the
   same-named child `EditNodeAnnotation` (object level: not composite).
3. `EditNodePropertyArr.getAllowedTypeKeys()` — fetches the values from the
   parent object; interpretable only in **hard parse mode**: the field must
   be resolved (`getJsonField() != null`, soft parse: no interpretation)
   and its element type must be `Object`, otherwise no restriction.

Where the semantics apply (jce):

- **`HardEditAdvisor`** (parse-modes concept 4.3 array/list): the row offers
  for a restricted array are filtered by `allowedTypeKeys` — the user does not
  even see the other implementations.
- **`AllowedTypeKeysValidator`** (diagnostic code `model.allowedTypeKeys`,
  registered as a tree validator in `CoreEditValidatorContributor`): every
  element of the restricted array — embedded via the cast name, via woodLink
  via the resolved target — must be in the list. Violation = ERROR
  with the element as source node; lands in WoodJsonJack via the
  `ValidationMarkerBridge` as a marker in the search-result view.

Soft parse: the annotation stays visible and editable but is not
interpreted (no descriptor, no field resolution) — the rule is
"hard parse mode only" by itself.

## Writer / parser

Unchanged: `EditNodeAnnotation` writes `"@allowedTypeKeys": [...]`
back, the parser reads `@`-keys without a grammar change (annotations concept,
step 0).

## Open follow-up steps (WoodJsonJack)

- Element combo box in the fields/collection editor filters by `getAllowedTypeKeys()`.
- Optional: badge on the restricted array node ("restricted: 2 types").

## Implementation status

- jsonCasted (2e77506): `repo.addAnnotation("allowedTypeKeys")` in
  `JsonRepoModel.getOrCreateRepo()`; `JsonRepoModelNGTest` 3/3, jc suite 217/217.
- jsonCasted_edit (65ef223, field-level addition follows): `AnnotationKeys.ALLOWED_TYPE_KEYS` /
  `ROOT_OBJECT_TYPE` (aliases to `JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS` / `JsonTerms.ROOT_OBJECT_TYPE`),
  `EditNodeAnnotation.getValues`, `EditNodeObject.getAnnotationValues`,
  `EditNodeProperty.getAllowedTypeKeys` (derived; field-level `@allowedTypeKeys:<field>` beats
  object level; object level only for array fields with element type `Object`; only when the field is
  resolved = hard parse; `EditNodePropertyArr` inherits the behavior), advisor filter in
  `HardEditAdvisor`, `AllowedTypeKeysValidator` (code `model.allowedTypeKeys`) registered in
  `CoreEditValidatorContributor`; `AllowedTypeKeysNGTest` 9/9,
  jce suite 240/240.
