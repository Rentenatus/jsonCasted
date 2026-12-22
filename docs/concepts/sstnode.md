# SstNode Concept: a common node view for the parse and edit layers

**Status**: concept decided, not yet implemented. Branch `feature/repo-allowed-type-keys`.

Implementations of this node view: `JsonNode` (JSON parse layer), `EditNode` (jce edit layer), and —
decided 2026-12-20, see `lite-parse-model.md` — the Java Lite parse model
(`de.jare.javaparser.lite`, own `LiteNodeKind`, adapted to `DifferableNode`/`SstNode` via a lossy
kind mapping to `NodeKind.OBJECT`/`VALUE`).

## Motivation

Comparators (e.g. for sorting array elements in the editor) should be able to run on **one**
abstract node view — regardless of whether parse nodes (jc, `JsonNode`) or edit nodes (jce,
`EditNode`) lie underneath. A dual pipeline (jc adapter + jce adapter over a shared double DOM)
contradicts the layer-1 decision (the parse DOM is dropped after conversion, sidecar instead of a
second DOM). The runtime mapping parse→edit exists only transiently in the conversion walk
(`IdentityHashMap` in `JsonTreeConverter`) and is gone afterwards.

## Decision

A small interface **`SstNode` in its own package `de.jare.jsoncasted.sst`** (jc). It **extends the
already existing common read-only projection `DifferableNode`** (`de.jare.jsoncasted.diff` —
implemented by `JsonNode` (parse) and `EditNodeAbstract` (edit)), so the tree-walk contract
(`children()`, `getMemberKey()`, `getValue()`, `getLinkTarget()`) is inherited instead of duplicated.
On top of that, `SstNode` adds the typed scalar accessors, `nodeType()` (`JsonNodeType` on both
sides) and the resolution guards. Both hierarchies implement it **directly** — no adapter, no
double DOM:

- **jc:** `JsonNode implements SstNode` (JsonNode is a single concrete class — no
  subclasses, no ripple effects).
- **jce:** `EditNode extends SstNode` (sealed interface `permits EditNodeAbstract,
  EditNodeObject, EditNodeProperty, EditNodePropertyArr`). Because `EditNode` is sealed,
  **the compiler enforces** that every node class answers the contract — no forgotten cases at
  runtime. jce may know jc (dependency direction jc <- jce), jc does not know jce.

## The contract

```java
public interface SstNode extends DifferableNode {   // de.jare.jsoncasted.sst (jc)
    default String name() { return getMemberKey(); }
    JsonNodeType nodeType();                          // OBJECT/ARRAY/STRING/NUMBER/LONG/BOOLEAN - both sides have JsonNodeType
    SstNode child(String name);                       // direct child (subtree traversal); null on arrays
    // children() comes from DifferableNode: List<DifferableNode>

    // typed scalar accesses, pass-through from jc: null on type mismatch (not throwing)
    String asText();                                  // JsonNode: textValue; jce: getValue() on STRING
    Double asNumber();                                // JsonNode: numberValue; jce: getType()==NUMBER -> parse getValue()
    Long asLong();                                    // JsonNode: numberLongValue; jce: getType()==LONG -> parse getValue()
    Boolean asBoolean();                              // JsonNode: boolValue; jce: getType()==BOOLEAN -> parse getValue()

    default String scalarValue() { return getValue(); }   // raw string view (inherited from DifferableNode)

    boolean isModelResolved();                        // non-throwing: type/field resolved (also in soft parse)
    void requireModelResolved();                      // throws IllegalStateException when not resolved
}
```

### Mapping, parse side (JsonNode)

| SstNode | JsonNode |
|---|---|
| `name()` | `getMemberKey()` |
| `nodeType()` | `getType()` (JsonNodeType: STRING/NUMBER/LONG/BOOLEAN/OBJECT/ARRAY) |
| `asText()/asNumber()/asLong()/asBoolean()` | `asText()/asNumber()/asLong()/asBoolean()` — already exist, fields already typed, null on mismatch |
| `child(name)` | `asObjectValues().get(name)` |
| `children()` | `asObjectValues().values()` resp. `asArray()` |

JsonNode has no links/annotations in the edit sense; `isModelResolved()` = true (parse is always
"green"). `scalarValue()` is the default method of the interface.

### Mapping, edit side (EditNode), semantics per class

| Node type | Semantics |
|---|---|
| `EditNodeObject` | `child(name)` skips annotation children (comparators want data fields); `scalarValue()`/as* from `getValue()` + `getType()` |
| `EditNodeProperty` | as* from `getValue()` + `getType()` (NUMBER/LONG/BOOLEAN -> parse, else null); link stub: `asText()` = link target string resp. loosened value of the target when resolved |
| `EditNodePropertyArr` | `children()` = array rows; `child(name)` = null (elements have synthetic names) |
| `EditNodeAnnotation` | `children()` = string lines; not delivered by object `child()` anyway |

Typed as* accesses on the edit side derive from `getValue()` (String) + `getType()`
(`JsonNodeType`, maintained by the on-the-fly parser) — no own parsing of the node needed,
same null-on-mismatch semantics as jc. Thus comparators compare real numbers
(`asNumber()`/`asLong()`), `nodeType()` says which accessor applies.

## Green/throw rule (decided)

- If a (sub-)tree is **parsed** — also in soft parse, i.e. `isModelResolved() == true` —,
  the node answers **throw-free** like a parse node.
- If it is **not** parsed, the caller (e.g. sorting) simply **excludes** it
  ("not parsed = not sorted"). Soft parse is thus no problem.
- `requireModelResolved()` throws `IllegalStateException` only on a hard contract violation
  (hard parse mode: model query on an unresolved node). `isModelResolved()` is the
  non-throwing guard for soft parse.

## Usage

- **Comparators live in jc against `SstNode`** and run on both sides (parse like edit):
  - `de.jare.jsoncasted.sst.ComparatorSstNode` — interface extends `Comparator<SstNode>` with `key()`
    (sort-key description) and `then(fallback)` as a fallback chain (2nd, 3rd, ... level on equality).
  - `de.jare.jsoncasted.sst.impl` — the classic sorts: `ByString`, `ByNumber`, `ByScalar`
    (type-aware auto) via `AbstractFieldComparator` (field path **dot-recursive** `a.b.c`, coalesce `a|b`,
    explicit JSON `null` counts as missing, nulls-last, `desc` flag), as well as `ByName` (member key) and `ByType`
    (nodeType). Statically sorted (TimSort), hence deterministic.
  - `SstNodeComparators` remains as a factory (`byFieldPath`/`byFieldPaths`, `-` = desc, list = fallback chain).
- **Editor (wjj):** `SortNodesCommand` (jce) on an array property sorts the children by comparator
  (one undo step, one journal entry — array order is semantically relevant in JSON). Called only
  on green subtrees (`isModelResolved()`), see chapter "Sort annotation `@sortableList`" above.

## Sort annotation `@sortableList` and comparator declarations in the descriptor

**Decided** (was previously "no comparators in the model" — revised): the *declaration* of a
comparator is model knowledge and migrates as data into the descriptor, the *execution* remains
an editor matter. Concretely:

- **`de.jare.jsoncasted.sst.dsl.DslComparatorDef`** — serializable declaration: `name` (String,
  reference name for the whitelist), `spec` (String, the DSL from `sst.impl.DslComparator`, stored
  **unparsed**), `params` (LIST String, placeholders `${0}`, `${1}`, ... in the spec).
  `toComparator()` substitutes the params and calls `DslComparator.parse(spec)` — only there is
  the grammar checked. No classloading: jc never loads comparator implementations.
- **`de.jare.jsoncasted.sst.dsl.DslComparatorList`** — root object for global registry files
  (one file, many defs).
- **`de.jare.jsoncasted.sst.dsl.def.DslDescriptorDefinition implements JsonItemDefinition`** —
  own model for such registry files (`model.newJsonReflect(DslComparatorDef.class)`,
  root cast to `DslComparatorList`), analogous to `JsonModelDescriptorDefinition`.
- **Field declaration:** `JsonField.addComparator("byAge", "age")` attaches a `DslComparatorDef`
  to the new LIST `comparators` of the field. `JsonClass.describeDependencies` copies it into the
  `JsonFieldDescriptor`; `JsonModelDescriptorDefinition` registers `DslComparatorDef` and the
  field `comparators` on `descriptField` — thus the declaration is roundtrip-capable in the
  description.json. Order of the `addComparator` calls = offer order in the UI.
- **Whitelist annotation:** `JsonTerms.TERM_ANNOTATION_SORTABLE_LIST = "sortableList"`, only
  field-level form `"@sortableList:contents": ["byAge", "byNameDesc"]` (names, never specs),
  hard-parse only. Declaration in the model via `field.addAnnotation(TERM_ANNOTATION_SORTABLE_LIST)`.
  jce reads it as `EditNodeProperty.getSortableList()` (same pattern as
  `getAllowedTypeKeys()`).

**Order (when what happens):**
`Java model construction (attach name+spec as data to the field list)` -> `generate description
(comparators land in the JsonFieldDescriptor)` -> `parse description (data, no parse)` ->
`edit: read whitelist names + resolve against field comparators/registry` -> `sort: only here
`DslComparator.parse(spec)` + apply to the edit nodes` (only green subtrees,
`isModelResolved()`; unparsed = not sorted).

**Deliberately NOT included**

- No permanent parse<->edit mapping (layer-1 drop remains).
- No double DOM, no adapter wrapper.
- No `newComparatorSstNode(Class, params)`: no comparator classes as JsonClass in the model —
  that would be classloading through the back door. Specs remain strings in `DslComparatorDef`.
- The DSL grammar is **not** structurally modeled (level/path/function as objects):
  double representation, divergence risk. `DslComparator.parse` validates when sorting.

## Implementation status (branch `feature/sstnode`)

1. jc DONE (1197002 + ab957d6 + 80f7919): `de.jare.jsoncasted.sst.SstNode` (extends `DifferableNode`), `JsonNode implements SstNode`,
   `SstNodeComparators` + `ComparatorSstNode` + `sst.impl` (ByString/ByNumber/ByScalar/ByName/ByType,
   AbstractFieldComparator: dot-recursive, coalesce `a|b`, nulls-last, desc; `DslComparator.parse`: levels per comma
   with then() fallback, `-` desc, fn lower/upper/len/abs, `@meta`); meta pass-through
   (metaNumber size/length/type, metaString literal/value/key, jce +id/+name). Tests: SstNodeNGTest 4,
   SstNodeComparatorsNGTest 5, ComparatorSstNodeNGTest 5, DslComparatorNGTest 5.
2. jce DONE (b37dffe + 43f1a74): `EditNode extends SstNode` (sealed), implementation in `EditNodeAbstract`;
   SstNodeEditNGTest 4/4.
3. jc DONE (dcdcdad + 1a83112): sorting concept implemented — `sst.dsl.DslComparatorDef`/`DslComparatorList`/
   `sst.dsl.def.DslDescriptorDefinition` (registry files as JsonItemDefinition), `JsonTerms.TERM_ANNOTATION_SORTABLE_LIST`,
   `JsonField.addComparator(name, spec)` + `comparators` list, transport via `JsonFieldDescriptor.comparators`
   into the description (`JsonModelDescriptorDefinition` registers DslComparatorDef + the field), roundtrip-tested.
   Tests: DslDescriptorDefinitionNGTest 6, SortableFieldDescriptorNGTest 4; jc suite 247/247.
4. jce DONE (15742cf + 333f347): `AnnotationKeys.SORTABLE_LIST`, `EditNodeProperty.getSortableList()` +
   `getComparatorDefs()` (field-level composite, hard parse only), `SortableListValidator` (model.sortableList),
   `SortNodesCommand` (only green children are sorted, unresolved stay at their position; undo restores).
   Tests: SortableListNGTest 6, SortNodesCommandNGTest 4; jce suite 254/254.
5. wjj DONE: popup submenu "Sort" on sortable array properties (one entry per whitelisted name with
   spec label), `EDIT_SORT_PREFIX` command in `JackEditTree.sortBy(...)` -> `SortNodesCommand` via UndoManager
   (one undo step). wjj suite 270/270.

## References (research) — one node view for parse and edit layers

- Roslyn red-green trees (immutable green nodes reused across incremental reparses; red = current view): https://ori-lang.com/docs/compiler-design/04-parser/incremental-parsing/
- tree-sitter concrete syntax trees (CST with error/missing nodes): https://tree-sitter.github.io/tree-sitter/using-parsers/
