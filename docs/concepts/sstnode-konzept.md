# SstNode-Konzept: eine gemeinsame Knotensicht fuer Parse- und Edit-Layer

**Status**: Konzept beschlossen, noch nicht implementiert. Branch `feature/repo-allowed-type-keys`.

## Motivation

Komparatoren (z. B. fuer das Sortieren von Array-Elementen im Editor) sollen auf **einer**
abstrakten Knotensicht laufen koennen - unabhaengig davon, ob darunter Parse-Nodes (jc,
`JsonNode`) oder Edit-Nodes (jce, `EditNode`) liegen. Eine Doppel-Pipeline (jc-Adapter +
jce-Adapter ueber gemeinsamem Doppel-DOM) widerspricht der Layer-1-Entscheidung (Parse-DOM
wird nach der Konversion gedroppt, Sidecar statt zweitem DOM). Das Laufzeit-Mapping
Parse->Edit existiert nur transient im Conversion-Walk (`IdentityHashMap` in
`JsonTreeConverter`) und ist danach weg.

## Entscheidung

Ein kleines Interface **`SstNode` im eigenen Package `de.jare.jsoncasted.sst`** (jc). Es **erweitert die bereits
bestehende gemeinsame Read-only-Projektion `DifferableNode`** (`de.jare.jsoncasted.diff` - implementiert von
`JsonNode` (Parse) und `EditNodeAbstract` (Edit)), sodass der Baum-walk-Vertrag (`children()`, `getMemberKey()`,
`getValue()`, `getLinkTarget()`) geerbt statt dupliziert wird. Darauf setzt `SstNode` die typisierten Skalar-
Accessoren, `nodeType()` (`JsonNodeType` auf beiden Seiten) und die Resolution-Guards. Beide Hierarchien
implementieren es **direkt** - kein Adapter, kein Doppel-DOM:

- **jc:** `JsonNode implements SstNode` (JsonNode ist eine einzige konkrete Klasse - keine
  Subklassen, keine Ripple-Effekte).
- **jce:** `EditNode extends SstNode` (sealed interface `permits EditNodeAbstract,
  EditNodeObject, EditNodeProperty, EditNodePropertyArr`). Weil `EditNode` sealed ist,
  **erzwingt der Compiler**, dass jede Knotenklasse den Vertrag beantwortet - keine vergessenen
  Faelle zur Laufzeit. jce darf jc kennen (Abhaengungsrichtung jc <- jce), jc kennt jce nicht.

## Der Vertrag

```java
public interface SstNode extends DifferableNode {   // de.jare.jsoncasted.sst (jc)
    default String name() { return getMemberKey(); }
    JsonNodeType nodeType();                          // OBJECT/ARRAY/STRING/NUMBER/LONG/BOOLEAN - beide Seiten haben JsonNodeType
    SstNode child(String name);                       // direktes Kind (Subbaum-Durchdringung); null auf Arrays
    // children() kommt von DifferableNode: List<DifferableNode>

    // typisierte Skalar-Zugriffe, Durchschliff aus jc: null bei Typ-Mismatch (nicht werfend)
    String asText();                                  // JsonNode: textValue; jce: getValue() bei STRING
    Double asNumber();                                // JsonNode: numberValue; jce: getType()==NUMBER -> parse getValue()
    Long asLong();                                    // JsonNode: numberLongValue; jce: getType()==LONG -> parse getValue()
    Boolean asBoolean();                              // JsonNode: boolValue; jce: getType()==BOOLEAN -> parse getValue()

    default String scalarValue() { return getValue(); }   // Roh-String-Ansicht (geerbt aus DifferableNode)

    boolean isModelResolved();                        // nicht werfend: Typ/Feld aufgeloest (auch im Soft-Parse)
    void requireModelResolved();                      // wirft IllegalStateException wenn nicht aufgeloest
}
```

### Abbildung Parse-Seite (JsonNode)

| SstNode | JsonNode |
|---|---|
| `name()` | `getMemberKey()` |
| `nodeType()` | `getType()` (JsonNodeType: STRING/NUMBER/LONG/BOOLEAN/OBJECT/ARRAY) |
| `asText()/asNumber()/asLong()/asBoolean()` | `asText()/asNumber()/asLong()/asBoolean()` — existieren bereits, Felder schon typisiert, null bei Mismatch |
| `child(name)` | `asObjectValues().get(name)` |
| `children()` | `asObjectValues().values()` bzw. `asArray()` |

JsonNode hat keine Links/Annotationen im Edit-Sinne; `isModelResolved()` = true (Parse ist immer "gruen"). `scalarValue()` ist die default-Methode des Interface.

### Abbildung Edit-Seite (EditNode), Semantik pro Klasse

| Knotentyp | Semantik |
|---|---|
| `EditNodeObject` | `child(name)` ueberspringt Annotations-Kinder (Komparatoren wollen Datenfelder); `scalarValue()`/as* aus `getValue()` + `getType()` |
| `EditNodeProperty` | as* aus `getValue()` + `getType()` (NUMBER/LONG/BOOLEAN -> parse, sonst null); Link-Stub: `asText()` = Linkziel-String bzw. aufgelockerter Wert des Ziels wenn resolved |
| `EditNodePropertyArr` | `children()` = Array-Rows; `child(name)` = null (Elemente haben synthetische Namen) |
| `EditNodeAnnotation` | `children()` = String-Zeilen; wird von Objekt-`child()` sowieso nicht geliefert |

Typisierte as*-Zugriffe auf der Edit-Seite leiten aus `getValue()` (String) + `getType()`
(`JsonNodeType`, vom On-the-Fly-Parser gepflegt) ab — kein eigenes Parsen des Knotens noetig,
gleiche null-bei-Mismatch-Semantik wie jc. Damit vergleichen Komparatoren echte Zahlen
(`asNumber()`/`asLong()`), `nodeType()` sagt welcher Accessor greift.

## Green/Throw-Regel (beschlossen)

- Ist ein (Teil-)Baum **geparst** - auch im Soft-Parse, also `isModelResolved() == true` -,
  antwortet der Knoten **throw-frei** wie ein Parse-Node.
- Ist er **nicht** geparst, wird er vom Aufrufer (z. B. Sortierung) einfach **nicht** einbezogen
  ("nicht geparst = nicht sortiert"). Soft-Parse ist damit kein Problem.
- `requireModelResolved()` wirft `IllegalStateException` nur bei hartem Vertragsverstoss
  (Hard-Parse-Modus: Modellanfrage an unaufgeloesten Knoten). `isModelResolved()` ist der
  nicht-werfende Guard fuer Soft-Parse.

## Nutzung

- **Komparatoren liegen in jc gegen `SstNode`** und laufen auf beiden Seiten (Parse wie Edit):
  - `de.jare.jsoncasted.sst.ComparatorSstNode` — Interface extends `Comparator<SstNode>` mit `key()`
    (Sort-Key-Beschreibung) und `then(fallback)` als Fallback-Kette (2., 3., ... Ebene bei Gleichheit).
  - `de.jare.jsoncasted.sst.impl` — die klassischen Sortierungen: `ByString`, `ByNumber`, `ByScalar`
    (typ-aware auto) über `AbstractFieldComparator` (Feldpfad **dot-rekursiv** `a.b.c`, Coalesce `a|b`,
    explizites JSON-`null` gilt als fehlend, nulls-last, `desc`-Flag), sowie `ByName` (Member-Key) und `ByType`
    (nodeType). Statisch sortiert (TimSort), daher deterministisch.
  - `SstNodeComparators` bleibt als Factory (`byFieldPath`/`byFieldPaths`, `-` = desc, Liste = Fallback-Kette).
- **Editor (wjj):** `SortNodesCommand` (jce) auf einem Array-Property sortiert die Kinder per Komparator
  (ein Undo-Schritt, ein Journal-Eintrag - Array-Reihenfolge ist in JSON semantisch). Aufruf nur
  ueber gruene Teilbaeume (`isModelResolved()`), siehe Kapitel "Sortier-Annotation `@sortableList`" oben.

## Sortier-Annotation `@sortableList` und Komparator-Deklarationen im Descriptor

**Beschlossen** (war vorher "keine Komparatoren im Modell" - revidiert): die *Deklaration* eines
Komparators ist Modell-Wissen und wandert als Daten in den Descriptor, die *Ausfuehrung* bleibt
Editor-Sache. Konkret:

- **`de.jare.jsoncasted.sst.dsl.DslComparatorDef`** — serialisierbare Deklaration: `name` (String,
  Referenz-Name fuer die Whitelist), `spec` (String, die DSL aus `sst.impl.DslComparator`, wird
  **ungeparst** gespeichert), `params` (LIST String, Platzhalter `${0}`, `${1}`, ... im Spec).
  `toComparator()` substituiert die Params und ruft `DslComparator.parse(spec)` - erst dort wird
  die Grammatik geprueft. Kein Classloading: jc laedt nie Comparator-Implementierungen.
- **`de.jare.jsoncasted.sst.dsl.DslComparatorList`** — Root-Objekt fuer globale Registry-Dateien
  (eine Datei, viele Defs).
- **`de.jare.jsoncasted.sst.dsl.def.DslDescriptorDefinition implements JsonItemDefinition`** —
  eigenes Modell fuer solche Registry-Dateien (`model.newJsonReflect(DslComparatorDef.class)`,
  Root-Cast auf `DslComparatorList`), analog `JsonModelDescriptorDefinition`.
- **Feld-Deklaration:** `JsonField.addComparator("byAge", "age")` haengt eine `DslComparatorDef`
  an die neue LIST `comparators` des Feldes. `JsonClass.describeDependencies` kopiert sie in den
  `JsonFieldDescriptor`; `JsonModelDescriptorDefinition` registriert `DslComparatorDef` und das
  Feld `comparators` am `descriptField` - damit ist die Deklaration roundtrip-faehig in der
  description.json. Reihenfolge der `addComparator`-Aufrufe = Angebots-Reihenfolge im UI.
- **Whitelist-Annotation:** `JsonTerms.TERM_ANNOTATION_SORTABLE_LIST = "sortableList"`, nur
  Feld-Level-Form `"@sortableList:contents": ["byAge", "byNameDesc"]` (Namen, nie Specs),
  hart-parse only. Deklaration im Modell per `field.addAnnotation(TERM_ANNOTATION_SORTABLE_LIST)`.
  jce liest sie als `EditNodeProperty.getSortableList()` (gleiches Muster wie
  `getAllowedTypeKeys()`).

**Reihenfolge (wann passiert was):**
`Java-Modellbau (name+spec als Daten an die Feld-Liste haengen)` -> `Description generieren
(comparators landen im JsonFieldDescriptor)` -> `Description parsen (Daten, kein parse)` ->
`Edit: Whitelist-Namen lesen + gegen Feld-Comparatoren/Registry aufloesen` -> `Sort: erst hier
`DslComparator.parse(spec)` + Anwenden auf die EditNodes` (nur gruene Teilbaeume,
`isModelResolved()`; ungeparst = nicht sortiert).

**Bewusst NICHT included**

- Kein permanentes Parse<->Edit-Mapping (Layer-1-Drop bleibt).
- Kein Doppel-DOM, kein Adapter-Wrapper.
- Kein `newComparatorSstNode(Class, params)`: keine Comparator-Klassen als JsonClass im Modell -
  das waere Classloading durch die Hintertuer. Specs bleiben Strings in `DslComparatorDef`.
- Die DSL-Grammatik wird **nicht** strukturell modelliert (Level/Pfad/Funktion als Objekte):
  doppelte Repraesentation, Divergenzrisiko. `DslComparator.parse` validiert beim Sortieren.

## Umsetzungsstand (Branch `feature/sstnode`)

1. jc DONE (1197002 + ab957d6 + 80f7919): `de.jare.jsoncasted.sst.SstNode` (extends `DifferableNode`), `JsonNode implements SstNode`,
   `SstNodeComparators` + `ComparatorSstNode` + `sst.impl` (ByString/ByNumber/ByScalar/ByName/ByType,
   AbstractFieldComparator: dot-rekursiv, Coalesce `a|b`, nulls-last, desc; `DslComparator.parse`: Levels per Komma
   mit then()-Fallback, `-` desc, fn lower/upper/len/abs, `@meta`); Meta-Durchreichung
   (metaNumber size/length/type, metaString literal/value/key, jce +id/+name). Tests: SstNodeNGTest 4,
   SstNodeComparatorsNGTest 5, ComparatorSstNodeNGTest 5, DslComparatorNGTest 5.
2. jce DONE (b37dffe + 43f1a74): `EditNode extends SstNode` (sealed), Implementierung in `EditNodeAbstract`;
   SstNodeEditNGTest 4/4.
3. jc DONE (dcdcdad + 1a83112): Sortier-Konzept umgesetzt - `sst.dsl.DslComparatorDef`/`DslComparatorList`/
   `sst.dsl.def.DslDescriptorDefinition` (Registry-Dateien als JsonItemDefinition), `JsonTerms.TERM_ANNOTATION_SORTABLE_LIST`,
   `JsonField.addComparator(name, spec)` + `comparators`-Liste, Transport ueber `JsonFieldDescriptor.comparators`
   in die Description (`JsonModelDescriptorDefinition` registriert DslComparatorDef + das Feld), Roundtrip-getestet.
   Tests: DslDescriptorDefinitionNGTest 6, SortableFieldDescriptorNGTest 4; jc-Suite 247/247.
4. jce DONE (15742cf + 333f347): `AnnotationKeys.SORTABLE_LIST`, `EditNodeProperty.getSortableList()` +
   `getComparatorDefs()` (feld-level composite, hard parse only), `SortableListValidator` (model.sortableList),
   `SortNodesCommand` (nur gruene Kinder werden sortiert, unresolved bleiben an ihrer Position; undo restores).
   Tests: SortableListNGTest 6, SortNodesCommandNGTest 4; jce-Suite 254/254.
5. wjj DONE: Popup-Untermenue "Sort" an sortierbaren Array-Properties (ein Eintrag pro whitelisted Name mit
   Spec-Label), `EDIT_SORT_PREFIX`-Command in `JackEditTree.sortBy(...)` -> `SortNodesCommand` ueber UndoManager
   (ein Undo-Schritt). wjj-Suite 270/270.
