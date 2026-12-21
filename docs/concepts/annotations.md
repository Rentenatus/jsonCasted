# Annotations Concept in jsonCasted / WoodJsonJack

**See also**: [dependent-models.md](dependent-models.md) — type exports/imports between models; a future `@woodId` annotation would belong here.

## Overview

Annotations are metainformation marked with an `@` prefix in the wood JSON
(unlike real fields/attributes). Domain-wise they are features without a Java
mapping: a name, defined as an array of string, whose values are visible and
editable in the editor but play no role when deserializing into Java instances.

Two levels are intended:

- **Object annotations** hang on the type (`@hint` next to the fields of an
  object).
- **Field annotations** hang on the individual field (e.g. `@doc:profile`).

## Basic principle: uniformity of model and modeling

There is deliberately no separation between model world and instance world (the
EMF way). Everything is a modeling, and every thing can have a descriptive
model — the model description itself is only a modeling too, described by
`JsonModelDescriptorDefinition`.

Annotations fit into this uniformity like fields: the model declares the kind
(`@doc` as a string array), the modeling carries the values. The only
difference to a field is the missing Java mapping.

The deserializer is field-driven: it walks the declared fields of the model and
pulls values by name — everything else is invisible. `@`-keys are therefore
unconditionally harmless to the prototype system's input, even if they are not
declared in the model.

## Architecture: the model is the source of truth

The description files are only the serialized shadow of the model.
Annotations are therefore first-class model citizens and flow from there
downwards:

```
JsonModel (code, e.g. JsonConfigDefinition)
  -> JsonType (interface) / JsonClass / JsonField      (source: declared here)
     -> JsonClass.describeHead(...) -> JsonTypeDescriptor / JsonFieldDescriptor
        -> description file (e.g. ConfigDesc.json)      (transport only)
           -> editor (jsonCasted_edit / WoodJsonJack)
```

Declaration in the model:

```java
configRoot.addAnnotation("hint");                        // object level, without @
configRoot.getField("profile").addAnnotation("doc");     // field level, without @
```

## Fixed decisions (state after the discussion)

1. **JsonAnnotation is its own class** (model.item): name,
   optional declaration value, implicitly "string array". Not a JsonField subclass.
2. **Carrier: JsonType and JsonField via composition.** `JsonType` is an
   interface (JsonClass, JsonInter, JsonMap, JsonInterface, JsonUnknown),
   `JsonField` a class — technically there is no common base class. Solution:
   `JsonAnnotationSupport` (list + addAnnotation + getAnnotation), embedded in
   JsonClass and JsonField; JsonClass/JsonInter implement the API fully. JsonMap
   inherits from JsonClass and thus also carries annotations (maps are
   documentable like objects); only JsonUnknown stays empty.
3. **Deserialization:** annotations are not JsonField instances and are not in
   the fields map. The builder is not touched by the concept; `@`-keys are
   structurally invisible to it.
4. **Flow downwards:** `JsonClass.describeHead(JsonModelDescriptor)` and the
   JsonField→JsonFieldDescriptor conversion carry the annotations into the
   descriptors. `JsonModelDescriptorDefinition` gets an `annotations` entry on
   both definitions plus a definition for JsonAnnotation itself. Existing
   description files without the entry stay compatible (empty list).
5. **Syntax:**
   - object level: `@hint`
   - field level: composite key `@doc:profile` (separator `:`)
   - the model declares **without** `@` (`doc`), the JSON key and the save
     carry it (`@doc`).
6. **Editor view:** the composite key is resolved — the annotation is a child
   of the field node ("child of profile"). Children of a property node with an
   `@` name are NOT collection elements: the element-type propagation skips
   them; they type themselves from the field annotation of the model
   (string/ARRAY → inherited cast for the rows).
7. **Structural anchoring (edit mode):** if the target field is missing on load,
   NO synthetic field is created (the editor must not mutate data just by
   loading) — the annotation becomes a plain object annotation. The composite
   target is derived: if the annotation hangs on the field node, the target
   field is the parent node; if it hangs on the object, it is plain. There is no
   rescue and no auto-rebind: if the field is deleted, the annotation disappears
   with it (and returns with it, undo included). Re-anchoring is an explicit
   edit (move/paste).
8. **Tolerance:** undeclared `@`-keys are a WARNING in the editor, not an ERROR
   (free annotations). The builder ignores `@`-keys unconditionally anyway.
   Typos like `@dok` thus stay visible but do not block.
9. **transient flag: REMOVED.** Annotations are always persistent, there are no
   session-local annotations anymore. The original idea (hanging derived info
   like @javadoc into the tree only for the session) is waiting for a better
   home: a regeneration or slingshot diff that makes visible which parts of the
   file are generated and which are hand-edited.
11. **Default annotation doc:*** The basic model (`addBasicModel`) declares
   `doc:*` on all basic classes; the String class serves as the reference
   (analogous to `getJsonClass("Integer")`). Every type registered afterwards —
   objects (`newJsonReflect`, `newJsonClass`), enums, mappings, even directly
   `addClass`/`addInterface` — automatically adopts these default annotations;
   own declarations are not duplicated. Without a basic model nothing is
   adopted ("if present").

   **Mini-regex for composite targets:** the target of a composite key is a
   simple `*`-pattern: `*` matches any character sequence (including empty),
   all other characters are literal — `doc:*`, `doc:feature*`, `doc:*count`.
   The editor binding first checks the explicit field declaration, then the
   matching type patterns (specific beats pure). A pure `doc:*` on the type
   covers all its fields AND the object level ("documentable everywhere");
   prefix patterns stay field-specific. Thus every type carries ONE entry
   instead of one per field — the descriptors stay calm.

10. **Scope:** object level and field level; fields of EVERY type —
    also map- and array-valued fields (`@doc:settings`, `@doc:features`) are
    automatically covered, the composite key applies to all field annotations
    anyway. NOT annotatable: individual map keys and individual array elements
    (index anchors would be fragile).

12. **editString as a special annotation (editString concept):** `editString`
    is an object annotation on the type entry of a description file,
    declared in `JsonModelDescriptorDefinition` on `descriptType` (and thus
    freely declarable on every described type for own models). Its value is a
    string array with EXACTLY ONE element, the display template:
    `"@editString": ["${name} (${typ})"]`. Placeholders access the
    parameters/fields of the object, filters (upper, lower, substr, number,
    default) shape the values. editString is thus automatically visible and
    editable in the model editor (annotation row in the fields pane, editor B
    for string arrays). The builder stays @-blind: the adoption into the runtime
    descriptor does NOT run via the cast path, but via
    `JsonModelDescriptor.adoptEditStrings(raw)` from the raw JsonNode tree of
    the description file (call in JsonTreeConverter, jsonCasted_edit). An
    editor validator reports @editString arrays with null or more than one
    element. `JsonTypeDescriptor.editString` is runtime storage without
    serialization as a regular field.

13. **Declaration value (editString concept, general):** annotations may carry
    a VALUE on the declaration — the slot on `JsonAnnotation` (next to name) is
    the generic in-memory carrier for type knowledge that should live in the
    model itself without the model knowing what the value *means*. Factories:
    `JsonAnnotation.editString("${profile}")`, `JsonAnnotation.doc("Text")`,
    `JsonAnnotation.doc()` (wildcard, value-free). THE FILE FORM IS ALWAYS THE
    @-KEY: describe/saveAs emits value annotations as `"@name": [value]` on the
    type and field entry (carrier interface `JsonAnnotationCarrier` on
    JsonTypeDescriptor and JsonFieldDescriptor), the lines of the value become
    the array elements — javadoc-like, @doc may be multi-line. The annotation
    list of the file stays KIND-ONLY (only name — the reflection field `value`
    on descriptAnnotation is also removed). The parse reads the @-keys back:
    `JsonModelDescriptor.adoptAnnotationValues(raw)` sets the values on the
    declarations in the descriptor (array elements joined line-wise, a missing
    declaration is created). The runtime storage is the annotation itself (the
    editString special field on JsonTypeDescriptor is removed), the read side
    is generic: `getAnnotation(name).getValue()`. Instance values (@-keys on
    objects and fields of the modeling) stay untouched; the editString
    validator applies to the @-key form (single-element string array), @doc is
    exempt from it.

14. **woodHidden hides the row in the TREE only (decided 2026-12-21):** a field
    whose descriptor declares `@woodHidden` gets no own row in the wjj tree
    (`JackTreeModel.isHiddenLinkLeaf`), but the Object/Attributes panes
    deliberately still show it, and the field is parsed/serialized normally
    (the EditTree keeps it). Use case: `JsonRepo.repoName` — hidden as a row,
    but rendered into the node label via `@editString "Repository ${repoName}"`
    and visible in the panes. In the MODEL view (descriptor of the model) the
    field is not hidden either — the annotation applies to instances of the
    annotated type only, and ctor params live in the separate
    `constructorParams` list, not in `fields`.

## Open questions

1. **Namespace/source for annotations** (EMF-source idea): flat names per type
   suffice for the prototyping scope. Collisions only arise when several tools
   define their own annotations and both mean "doc". Not blocking for the first
   implementation; a later extension as `@source.name` would be a format change.
2. **Save path:** WoodJsonJack still has no tree-to-JSON writer. The transient
   filter no longer exists — annotations are always persistent. The builder
   principle ("field-driven, `@`-keys unconditionally invisible") has been
   verified against the real builder via a mini-harness (step 0, see below).

## Migration order

1. Model: `JsonAnnotation` + `JsonAnnotationSupport` + carrier
   (JsonType API, JsonClass, JsonInter, JsonField) — jsonCasted.
2. `describeHead`/field conversion + `JsonModelDescriptorDefinition`
   (both definitions + JsonAnnotation definition) — jsonCasted.
3. Editor binding: separate annotation view, tolerance rule, composite-key
   resolution, `@` children on the property node are not elements — jsonCasted_edit.
4. Parser/writer: `@`-keys need no grammar change; save flattens the child
   structure back into composite keys — jsonCasted io resp. with the first writer.
5. Tests: binding matrix (declared/undeclared/@-on-field/field-deleted/
   -reappears) as test cases, description roundtrip, later extension of the
   soft-parse assets with an annotation test file.

## Step 0: verification of the builder principle (done)

Mini-harness against the real parser/builder with the config model
(JsonConfigDefinition): JSON with `@hint` (object level),
`"@doc:comments"` / `"@doc:profile"` (field level) and the typo
`@dok` next to complete real fields.

Results:

1. The raw parser (JsonParserService) delivers `@`-keys unchanged: `@hint`
   unquoted, composite keys only quoted (see point 2). No exception.
2. Composite keys must NOT be written unquoted: key accumulation ends at the
   FIRST colon, the rest (`profile:`) falls into the parser's value collection —
   the earlier silent loss is fixed and is now reported as a missing separator
   (Unexpected characters after the value). Unquoted composite keys thus fail
   loudly and clearly instead of silently disappearing.
   `"@doc:profile": [...]` works today without any grammar change.
3. The descriptor-driven conversion (JsonNodeConverter) filters `@`-keys like
   all undeclared keys BEFORE the builder.
4. The builder (JsonReflectBuilder.buildFields runs over the model's
   keysForBuildIterator) is structurally blind: ConfigRoot is built completely
   and correctly with all annotation keys in the input, `@dok` is harmless too.

With this, the principle from decision 3 is nailed down; open question 2 is
settled except for the save path (writer).

## Related, already fixed topics

- skippingEmpty (analogous to skippingNulls, default false) omits empty
  collections and maps when writing; the self-description
  (JsonModelDescriptorDefinition) uses it so the descriptors come out without
  empty [] noise. On load, a missing key equals an empty list — the roundtrip is
  safe.
- The JSON parser needs no grammar change for `@`-keys: unquoted keys are
  accumulated up to the colon, `@hint: [...]` yields the key `@hint` by itself.
  Composite keys like `@doc:profile` must be written QUOTED
  (`"@doc:profile": [...]`), see step 0.
- The `_wood*` metadata (isMetadataKey in the TreeConverter) stays untouched:
  it is filtered, annotations are meant to be visible in the tree.
- Element-type propagation and map semantics (mappingAllFields) work for
  annotations analogously to fields, as long as the binding runs via the model.
