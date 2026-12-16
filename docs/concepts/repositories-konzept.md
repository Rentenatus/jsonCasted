# Repositories-Konzept: JsonRepo-Inhalte einschraenken ueber @allowedTypeKeys

**Status**: beschlossen; Umsetzung auf Branch `feature/repo-allowed-type-keys`
(jsonCasted, jsonCasted_edit, WoodJsonJack).
**Siehe auch**: [abhaengige-modelle-konzept.md](abhaengige-modelle-konzept.md) — Typ-Sichtbarkeit PUBLIC/PROTECTED und Export/Import zwischen Modellen (Repo-Ebene vs. Modell-Ebene).

## Ausgangslage

`JsonRepoModel.getOrCreateRepo()` (jsonCasted, `model/JsonRepoModel.java`) beschreibt die
Repository-Klasse als **eine** unrestrictete Objektklasse:

- `contents`: LIST von `Object` (dem Root-Interface, `JsonUnknown("Object")`),
  `makeAsDefinitional()` - hier landen die polymorphen Eintraege, z. B. 666
  Calculator-Implementierungen hinter stabilen Typ-Keys,
- `subRepos`: LIST von `JsonRepo` (selbstreferenziell),
- `repoName`: String.

Das Repository-Pattern (DDD, Aggregat-Persistence) ist bewusst NICHT gewuenscht.
Gefordert ist: pro Instanz einschraenken koennen, welche Implementierungen in
`contents` auftauchen duerfen (z. B. nur `Calculator22` und `Calculator42`) - und
das **auf Modellierungsebene**, ohne die Klasse zu veraendern.

Abgelehnte Alternativen (Diskussion im Protokoll):

- `asRestrictable()`-Flag am JsonField - unnoetig, die Annotationsdeklaration ist die Markierung.
- Meta-Feld am Array - JSON-Arrays koennen keine Metafelder tragen.
- `(Calculator22|Calculator42)[...]` als Cast-Erweiterung - Parsefehler heute,
  Grammatikaenderung + Union-Cast-Semantik; bewusst nicht gewaehlt.
- `_allowedTypeKeys` mit Underscore - der `_`-Namespace ist strukturelle
  Metadaten (`_class`, `_wood*`, gefiltert durch `isMetadataKey`), im Editor
  unsichtbar; Annotationen sind per Konzept `@`-Keys.

## Entscheidung

Eine **Objekt-Level-Annotation** `allowedTypeKeys`, deklariert am JsonRepo-Typ:

```java
// JsonRepoModel.getOrCreateRepo()
repo = newJsonReflectIndividually(JsonRepo.class, "JsonRepo");
repo.addCParam("repoName", getJsonClass("String"));
JsonField contents = repo.addField("contents", asObject, LIST).makeAsDefinitional();
// ONLY the field level form is declared for JsonRepo: "@allowedTypeKeys:contents",
// anchored at the contents field node. A bare object level "@allowedTypeKeys" stays undeclared (WARNING).
contents.addAnnotation(JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS);
repo.addField("subRepos", repo, LIST).makeAsDefinitional();
```

`JsonRepo.java` (die Java-Bohne) bleibt unangetastet - Annotationen haben keine
Java-Abbildung, der Builder bleibt `@`-blind (Annotationskonzept, Entscheidung 1/3).

Die Modellierung traegt die Einschaenkung in der Instanz (Feld-Level, Composite-Key gequoted):

```json
{
  "_class": "JsonRepo",
  "repoName": "calcs",
  "@allowedTypeKeys:contents": ["Calculator22", "Calculator42"],
  "contents": [ {"_class": "Calculator22", "...": "..."}, {"_woodLink": "calc::42"} ]
}
```

## Anwendbarkeitsregel

Zwei Formen, **Feld-Level schlaegt Objekt-Level**:

1. **Feld-Level** (Composite-Key, Ziel direkt am Feldknoten verankert) - gilt fuer genau dieses Array-Feld,
   unabhaengig vom Elementtyp. **Fuer JsonRepo deklariert** (siehe oben):

   ```json
   { "_class": "JsonRepo", "repoName": "calcs",
     "@allowedTypeKeys:contents": ["Calculator22", "Calculator42"],
     "contents": [ ... ] }
   ```

2. **Objekt-Level** (generisch, fuer Typen, die die Annotation am Typ deklarieren) - wirkt auf die
   Array-Felder des annotierten Objekts, deren **Elementtyp das Root-Interface `Object`** ist - bei
   `JsonRepo` also auf `contents`, nicht auf `subRepos` (Elementtyp `JsonRepo`). **Nicht fuer JsonRepo
   deklariert** - dort bleibt die bare Objekt-Level-Form undeklariert (WARNING).

   ```json
   { "_class": "JsonRepo", "repoName": "calcs",
     "@allowedTypeKeys": ["Calculator22", "Calculator42"],
     "contents": [ ... ] }
   ```

Eine Annotation kann **nie Array-Element** sein: JSON-Arrays enthalten nur Werte (keine Key-Value-Paare), und
`@`-Kinder eines Property-Knotens sind laut Annotationskonzept (Entscheidung 6) keine Collection-Elemente.

## jce: die Annotation als Edit-Information (Hard-Parse-Modus)

Der Speicher bleibt die Annotation selbst (`EditNodeAnnotation` ist
Serialisierungs- und Edit-Form, Writer schreibt `"@" + name` zurueck). Die
Edit-Information wird **abgeleitet, nie dupliziert** - kein Drift, Undo/Redo
inklusive:

1. `AnnotationKeys.ALLOWED_TYPE_KEYS = "allowedTypeKeys"` - Namenskonvention
   statt eigenem Flag.
2. `EditNodeObject.getAnnotationValues(String)` - liest die String-Zeilen des
   gleichnamigen Kind-`EditNodeAnnotation` (Objekt-Level: nicht composite).
3. `EditNodePropertyArr.getAllowedTypeKeys()` - holt die Werte vom
   Eltern-Objekt; nur interpretierbar im **Hard-Parse-Modus**: das Feld muss
   aufgeloest sein (`getJsonField() != null`, Soft-Parse: keine Interpretation)
   und sein Elementtyp muss `Object` sein, sonst keine Einschraenkung.

Wo die Semantik greift (jce):

- **`HardEditAdvisor`** (Parse-Modi-Konzept 4.3 Array/Liste): die Zeilen-Angebote
  fuer ein eingeschraenktes Array werden auf `allowedTypeKeys` gefiltert - die
  uebrigen Implementierungen sieht der Nutzer gar nicht.
- **`AllowedTypeKeysValidator`** (Diagnostic-Code `model.allowedTypeKeys`,
  als Tree-Validator im `CoreEditValidatorContributor` registriert): jedes
  Element des eingeschraenkten Arrays - eingebettet ueber den Cast-Namen, per
  woodLink ueber das aufgeloeste Ziel - muss in der Liste stehen. Versto = ERROR
  mit dem Element als Quellknoten; landet in WoodJsonJack ueber die
  `ValidationMarkerBridge` als Marker in der Search-Result-Ansicht.

Soft-Parse: die Annotation bleibt sichtbar und editierbar, wird aber nicht
interpretiert (kein Descriptor, keine Feldaufloesung) - die Regel ist
"hard parse mode only" von selbst.

## Writer / Parser

Unveraendert: `EditNodeAnnotation` schreibt `"@allowedTypeKeys": [...]`
zurueck, der Parser liest `@`-Keys ohne Grammatikaenderung (Annotationskonzept,
Schritt 0).

## Offene Folgeschritte (WoodJsonJack)

- Element-Combobox im Fields/Collection-Editor filtert nach `getAllowedTypeKeys()`.
- Optional: Badge am eingeschraenkten Array-Knoten ("restricted: 2 types").

## Umsetzungsstand

- jsonCasted (2e77506): `repo.addAnnotation("allowedTypeKeys")` in
  `JsonRepoModel.getOrCreateRepo()`; `JsonRepoModelNGTest` 3/3, jc-Suite 217/217.
- jsonCasted_edit (65ef223, Feld-Level-Ergaenzung folgt): `AnnotationKeys.ALLOWED_TYPE_KEYS` /
  `ROOT_OBJECT_TYPE` (Aliase auf `JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS` / `JsonTerms.ROOT_OBJECT_TYPE`),
  `EditNodeAnnotation.getValues`, `EditNodeObject.getAnnotationValues`,
  `EditNodeProperty.getAllowedTypeKeys` (abgeleitet; Feld-Level `@allowedTypeKeys:<feld>` schlaegt
  Objekt-Level; Objekt-Level nur fuer Array-Felder mit Elementtyp `Object`; nur bei aufgeloestem
  Feld = Hard-Parse; `EditNodePropertyArr` erbt das Verhalten), Advisor-Filter in
  `HardEditAdvisor`, `AllowedTypeKeysValidator` (Code `model.allowedTypeKeys`) im
  `CoreEditValidatorContributor` registriert; `AllowedTypeKeysNGTest` 9/9,
  jce-Suite 240/240.
