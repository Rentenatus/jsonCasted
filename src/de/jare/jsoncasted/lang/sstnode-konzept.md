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
- **Editor (wjj):** `SortCommand` auf einem Array-Property sortiert die Kinder per Komparator
  (ein Undo-Schritt, ein Journal-Eintrag - Array-Reihenfolge ist in JSON semantisch). Aufruf nur
  ueber gruene Teilbaeume (`isModelResolved()`), siehe `@sortableList`-Annotation
  (repositories-konzept.md als aehnliches Feld-Annotation-Muster).

## Bewusst NICHT included

- Kein permanentes Parse<->Edit-Mapping (Layer-1-Drop bleibt).
- Kein Doppel-DOM, kein Adapter-Wrapper.
- Keine Komparatoren im Modell/Descriptor (ueberfluessig - Sortieren der Modellierung ist
  EditNode-Sache; generiertes System kann der User selbst programmieren).

## Umsetzungsstand (Branch `feature/sstnode`)

1. jc DONE (1197002 + ab957d6): `de.jare.jsoncasted.sst.SstNode` (extends `DifferableNode`), `JsonNode implements SstNode`,
   `SstNodeComparators` (byFieldPath/byFieldPaths: numerisch-aware, nulls-last, Coalesce `a|b`, mehrstufig mit `-`,
   stabil); Tests `SstNodeNGTest` 4/4 + `SstNodeComparatorsNGTest` 5/5, jc-Suite 236/236 (SstNodeNGTest 4, SstNodeComparatorsNGTest 5, ComparatorSstNodeNGTest 5, DslComparatorNGTest 5). DSL: DslComparator.parse (Levels per Komma mit then()-Fallback, - desc, fn lower/upper/len/abs, Pfad dot-rekursiv, | Coalesce, @meta); Meta: SstNode.metaNumber(size/length/type, jce +id), metaString(literal/value/key, jce +name via permittedValues).
2. jce DONE (b37dffe): `EditNode extends SstNode` (sealed), Implementierung zentral in `EditNodeAbstract`
   (nodeType, child() skippt Annotations-Kinder/null auf Arrays, as* aus getValue()+getType() mit null bei
   Mismatch, isModelResolved = OKAY-Status, requireModelResolved wirft); `SstNodeEditNGTest` 3/3,
   jce-Suite 244/244 (SstNodeEditNGTest 4/4 inkl. Meta id/enum-name), wjj-Suite 270/270.
3. wjj TODO: `SortCommand` + Popup/Collection-Editor-Aktion an sortierbaren Array-Feldern (nur gruene Teilbaeume,
   `isModelResolved()`).
