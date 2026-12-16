# Konzept: Abhängige Modelle — Export/Import von PUBLIC-Typen und ID-Vergabe bei Geburt

**Status**: beschlossen und umgesetzt (develop-Phase). Das alte Export-Set (`addExport`/`addExportFrom`/`addAllPublic*`, runtime-only, nie serialisiert, ohne Produktionskonsumenten) wurde entfernt — PUBLIC an der Visibility ist die einzige Export-Regel.
**Betroffene Projekte**: `jsonCasted` (Model, Visibility, Writer), `jsonCasted_edit` (Builder/Phase 2, AddNodeCommand, Validator), `WoodJsonJack` (Editor-Sichtbarkeit). Doku-Querverweise siehe §9.

---

## 1. Ausgangslage / Problem

Zwei Modelle beschreiben dieselbe fachliche Schnittstelle redundant, z. B.:

- Modell A (Rechenkern Teil 1): `Tarif` → `Basistein` → `TarifTarifierung`
- Modell B (Teil 2): `Produkt` → `Tarif` → `ProduktTarifierung`

`Tarif` in beiden Modellen zu definieren macht das System instabil (zwei Definitionen derselben Identität, Drift bei Änderungen, Reroll/Diff mehrdeutig). Gewünscht: `Tarif` **einmal** in A definieren, als PUBLIC exportieren, in B importieren — und die Modellabhängigkeit B→A verbuchen.

## 2. Zielbild

- Ein Typ wird genau einmal definiert; abhängige Modelle **importieren** die Exporte des Basis-Modells.
- Nur explizit als PUBLIC markierte Typen sind exportierbar/referenzierbar — alles andere ist PROTECTED (intern).
- Instanzen von PUBLIC-Typen bekommen ihre wood-ID **bei Geburt** — egal ob Objekt per Editor, Server oder Writer entsteht.
- Phase 2 (Deserialisieren) vergibt keine IDs, sondern vertraut auf saubere Modellierung; ein Validator meldet Verstöße.

## 3. Sichtbarkeit: PUBLIC / PROTECTED (Semantik-Erweiterung)

`JsonTypeVisibility` (jc, `model/JsonTypeVisibility.java`) sitzt an jedem `JsonType` (`getVisibility()`, `asPublic()`, `asProtected()`); konsumiert wird sie vom Import-Fallback (`importPublics` + Ghost-Regel, §11) und der Descriptor-Visibility. Das frühere Export-Set von `JsonModel` wurde als obsolet entfernt.

**Erweiterte Bedeutung (beschlossen):**

| Wert | Bedeutung |
|---|---|
| `PUBLIC` | Typ ist im Repo sichtbar, **in andere Modelle exportierbar** und **potentiell referenzierbar** — Instanzen dieses Typs bekommen bei Geburt eine wood-ID |
| `PROTECTED` | Nur für Submodule/Kind-Modelle sichtbar; nicht exportierbar, keine ID-Garantie |

**Default kippt auf `PROTECTED`** (`JsonClass.java:97,129` etc.): Nur explizit als PUBLIC gesetzte Typen (z. B. `Tarif`) verlassen das Modell. Bestehendes Verhalten bricht gezielt (develop-Phase, geringer Blast Radius).

Zwei Mechanismen sind zu unterscheiden (siehe auch §8):
- **Intra-Modell-Vererbung**: `newJsonReflect(clazz, parent)` / `JsonClass.addFromSuperclass(parent)` — Felder erben innerhalb eines Modells.
- **Inter-Modell-Export**: PUBLIC-Visibility + Import (`importPublics`, dieses Konzept) — Typen werden zwischen Modellen geteilt.

## 4. Export/Import-Mechanik

1. **Export**: Basis-Modell A markiert `Tarif` per `asPublic()` — PUBLIC allein ist die Export-Regel (das frühere Export-Set ist entfernt).
2. **Import**: Abhängiges Modell B deklariert die Abhängigkeit — neu im Descriptor: `JsonModelDescriptor.imports` (Liste von Modell-Referenzen, analog zu Bundle-`imports` in `project-imports.md`). Damit ist B→A maschinenlesbar verbucht (Editor, Reroll, Diff, BAK sehen die Kette).
3. **Cross-Model-Typauflösung (umgesetzt, §11)**: B löst Feldtypen zuerst in eigenen Klassen, dann über `importPublics` in den importierten Modellen gegen deren PUBLIC-Exporte (als externe Ghosts inkl. Annotationen/editString).

## 5. Zwei Sichten auf die Modelle (getrennte Ebenen)

- **Typ-Ebene** (Editor + Builder Phase 1, Hard-Parse/Validierung): nur B + A.export sichtbar. B parst Felder vom Typ `Tarif` gegen A's exportierte Descriptoren.
- **Instanz-Ebene** (Builder Phase 2, Linkauflösung): B's Builder kennt A's interne (PROTECTED) Typen nicht. A ist bereits deserialisiert und liegt als id→Object-Map vor (bei uns `EditLinkingSet.objectIdMap`/`linkMap`, cross-file in wjj via `EditBundle.resolveLink`). `_woodLink: "a::id"` löst B nur gegen diese Map auf und hängt die Referenz ein — ohne Tarif-Klassen zu bauen.

## 6. ID-Vergabe: bei Geburt, an zwei Schreib-Stellen

PUBLIC ⇒ Instanz hat wood-ID von Geburt. Vergeben wird an genau zwei Stellen:

1. **Editor/UI beim Anlegen**: `AddNodeCommand` (jce) — neuer Knoten mit PUBLIC-Typ bekommt sofort `IdGenerator`-ID.
2. **Writer/Serialisieren** (jc, `DefinitionsContext`/`ObjectWriteWalker`): spätestens beim Schreiben bekommt jedes PUBLIC-Objekt seine ID — damit auch server-/API-seitig erzeugte Objekte identitätsbehaftet sind.

**Phase 2 (Deserialisieren) ist reiner Verbraucher**: liest IDs, vergibt keine. Fehlende ID bei PUBLIC-Instanz = Modellierungsfehler, gemeldet durch Validator `model.woodId.missingOnPublicType` (fehlende IDs erzeugen sonst unsichtbare Objekte — z. B. Tarife, die nirgends verlinkt werden können).

## 7. Vergleich EMF

EMF/XMI: Containment-Kinder haben **keine** ID (inline serialisiert); ID nur bei cross-resource reference. Unser Modell: PUBLIC-Typ ⇒ ID bei Geburt (eager innerhalb exponierter Typen), weil Links in wjj first-class sind und Reroll/Diff/BAK stabile Identität von Geburt an brauchen. PROTECTED entspricht EMFs Containment (keine Identität, inline).

## 8. Bezug zu bestehenden Konzepten

- `definitions.md`: Definitions-Scope auf Objekt-Ebene (CONTAINMENT inline vs. Referenz) — orthogonal; wood-ID ist die Identität, `JsonDefinitions` der Ort.
- `repositories.md`: Repos mit `@allowedTypeKeys`; Visibility bleibt Typ-Ebene, allowedTypeKeys Repo-Ebene.
- `wood-id-notation.md`: `<"id">`-Notation, ID-Vergabe-Politik am Feld (write-seitig, `DefinitionsContext`); §6 dieses Konzepts erweitert um „ID bei Geburt für PUBLIC".
- `project-imports.md` (wjj): Bundle-Imports als Analogon für Modell-Imports (`JsonModelDescriptor.imports`).

## 9. Offene Punkte / TODO

- [x] Default `PUBLIC`→`PROTECTED` in `JsonClass`/`JsonInterface` umgestellt (`JsonUnknown` war schon PROTECTED).
- [x] `JsonModelDescriptor.imports`-Feld + Meta-Modell (`JsonModelDescriptorDefinition`: `imports` als String-Liste, null-Default, wird nur bei Importen geschrieben).
- [x] Cross-Model-Typauflösung: `JsonModel.importPublics(other)` + `JsonModelDescriptor.addImportedModel(ref, desc)`; `getType`/`getTypePerceptive` (Descriptor) und `getJsonClass`/`getJsonInter` (JsonModel) fallen bei Miss in die importierten Modelle zurück — **nur deren PUBLIC-Typen**, zyklussicher (visited-set). Verbleibend offen: file-seitiges Wiring in wjj (import-Referenz aus model.json auf die Modell-Datei auflösen und `addImportedModel` beim Laden aufrufen).
- [x] ID-Vergabe: Editor-seitig im Funnel `EditTree.addChild` (jce — deckt `AddNodeCommand`, Paste, Undo-of-Delete ab), writer-seitig in `ObjectWriteWalker.writeObjectProf`/`prefixedWoodId` (jc).
- [x] Validator `model.woodId.missingOnPublicType` (`PublicTypeWoodIdValidator`, jce, registriert in `CoreEditValidatorContributor`).
- [x] Visibility **erstmals testen** (`PublicTypeWoodIdNGTest`, jc: Default PROTECTED, asPublic, Writer-ID bei PUBLIC-Containment, INLINE/PREFIXED, Descriptor-Roundtrip). Export-Set entfernt.
- [x] Querverweise in `repositories.md`, `definitions.md`, `wood-id-notation.md`, `annotations.md`, wjj `project-imports.md`.

## 10. Umsetzungsstand (develop, nicht committed)

- **Visibility auf Descriptor-Ebene**: `JsonTypeDescriptor.visibility` (null = PROTECTED-Default, nur explizites PUBLIC wird in die Beschreibungsdatei geschrieben), Meta-Modell-Feld in `JsonModelDescriptorDefinition` (`visibility` als Enum `JsonTypeVisibility`, inkl. `getByName` am Enum für den Parser), Propagation über `JsonClass/JsonInterface.describeHead`.
- **ID bei Geburt, Editor (jce)**: `EditTree.addChild` ruft `assignBirthWoodIds` nach der Typzuordnung und vor `registerWoodLinks` auf — PUBLIC-Objekt ohne ID bekommt `max(numeric ids in linking set) + 1`.
- **ID bei Geburt, Writer (jc)**: `ObjectWriteWalker.writeObjectProf` schreibt `_woodObjectId` auch für owned/containment-Kinder, wenn der Typ PUBLIC ist (INLINE bleibt explizit identitätslos; PREFIXED schreibt den Prefix auch für PUBLIC-Containment). Record wird spätestens via `DefinitionsContext.getOrCreate` angelegt.
- **Validator (jce)**: `PublicTypeWoodIdValidator` mit CODE `model.woodId.missingOnPublicType` (ERROR), registriert in `CoreEditValidatorContributor`.
- **Model-Imports (jc)**: `JsonModel.importPublics(other)` verbucht die Abhängigkeit (`imports` im Descriptor, serialisiert) und wired `other.getOrCreateDescriptor()` als `importedModels`. Fallback-Auflösung nur für PUBLIC-Typen der importierten Modelle; eigene Typen schatten Importe (Shadowing); Zyklen terminieren über visited-set. Beachte: visibility wird beim Descriptor-Build (describeHead) snapshotted — `asPublic()` vor dem ersten `getOrCreateDescriptor()` setzen. Runtime-Wiring (`importedModels`) wird nicht serialisiert; nach dem Laden einer Beschreibungsdatei per `addImportedModel` re-wiren.
- **Tests**: jc `PublicTypeWoodIdNGTest` (8), jce `PublicTypeBirthIdNGTest` (5), jc `ModelImportsNGTest` (5: PUBLIC-Fallback, PROTECTED unsichtbar, Shadowing, Zyklen, Datei-Roundtrip), jc `ExternalGhostNGTest` (4), jce `ExternalTypeEmbeddingNGTest` (2). Suiten: jc 276/276, jce 296/296, wjj 313/313 (0 Failures).

## 11. Externe Typen (Ghosts) — Import-Typen in B sind sichtbar, aber nie baubar

**Problem:** B importiert `Tarif` (PUBLIC aus A). Tarif's Felder/Konstruktoren referenzieren JsonTypes, die nicht in B sind (z. B. A-interne PROTECTED Typen). Ohne Regelung würde B entweder crashen oder — schlimmer — `describeDependencies` kopiert die transitive Hülle (Tarif + A-Interna) als eigene `describedTypes` nach B (Drift; B's model.json enthält A-Interna), und der Builder könnte Tarif inline bauen, obwohl B laut §5 Tarif nie baut, sondern nur linkt (`_woodLink: "a::id"` gegen die id→Object-Map).

**Beschlossen:**

- `JsonTypeDescriptor.external` (Boolean, null = eigener Typ; nur TRUE wird serialisiert): Markierung für Ghost-Views importierter Typen.
- **Ghost-Fallback**: `JsonModelDescriptor.getType/getTypePerceptive` liefern bei Import-Miss einen **gecachten Ghost** (`modelRef::typeName`) des PUBLIC-Typs aus dem importierten Modell — Struktur (Felder, Ctor-Params, Annotationen, permittedValues) sichtbar, `external=TRUE`, aber **`visibility` bleibt null (nicht PUBLIC!)**. Das PUBLIC-Gate passiert an dem *echten* Typ im exportierenden Modell, bevor der Ghost gebaut wird; der Ghost selbst ist in B nicht PUBLIC und damit **nicht re-exportierbar** (nicht PUBLIC in B, kein eigener `describedTypes`-Eintrag; transitiver Import C→B→A funktioniert über das `external`-Marker, das den Ghost durch die Kette trägt). Feldtypen der Ghost-Felder referenzieren nur Namen und werden lazy wieder über `getType` aufgelöst (PUBLIC → wieder Ghost, PROTECTED → null → Warning). **Die Rekursion terminiert**, weil nichts eager kopiert wird. Ghosts landen nie in `describedTypes`.
- **Klassen-basierter Lookup mit Fallback (Review-Fix F5)**: `JsonModel.getJsonClass(Class<?>)` delegiert an die String-Überladung mit Import-Fallback — Writer/Converter (`ObjectGetter`, `ObjectCircleScannerWalker`) finden eine importierte PUBLIC-Instanz (Phase 2) per Java-Klasse in B, sonst NPE „No description found“.
- **PUBLIC-Regeln greifen nicht auf Ghosts** (Review-Fix F2/F3): `EditTree.assignBirthWoodIds` und `PublicTypeWoodIdValidator` schließen `external` aus, ebenso Link-Stubs (`isLinkReference`) — ein Ghost in B bekommt keine birth-id und meldet keinen missing-id-Fehler; in B ist die korrekte Form immer der `_woodLink`-Stub.
- **No-Copy-Regel**: `JsonClass/JsonMap.describeDependencies` kopiert einen Feldtyp nicht, wenn `context.getTypeViaImports(name)` ihn als importierten PUBLIC-Typ auflöst. `JsonModel.describe()` wired die Imports **vor** dem `describeDependencies`-Lauf.
- **Bau-Verbot**: `BuilderService.buildObject/buildList/buildValue` verweigern externe Typen (`model.isOwnClass/isOwnInterface`): „must be linked, not built“ — B baut Tarif nie; Phase 2 hängt die fertige A-Instanz aus der id→Object-Map ein. Das Verbot ist **immer ein harter Fehler** (`externalTypeException` wirft unabhängig vom lenienten `throwClassEx` — ein stilles null würde ein unsichtbares Loch im Objektgraph reißen); im Maven-Build durch `ExternalGhostNGTest.testBuilderRefusesExternalType[EvenInLenientMode]` abgesichert.
- **Editor**: `ExternalTypeEmbeddingValidator` (jce, CODE `model.externalType.embedded`, WARNING): Objektknoten mit externem Typ, der kein `_woodLink`-Stub ist = Einbettung → Warnung. Link-Stubs sind die korrekte Form.
- **Zwei Sichten konsistent** (§5): In B ist Tarif ein externer Ghost (Struktur sichtbar, nicht baubar); die volle Auflösung inkl. A-interner Typen passiert auf A's eigener Ressource (wjj rechts am Link-Ziel).
- **UI-/Swing-Ebene (wjj) geprüft**: Die `DefaultMutableTreeNode` verpackt die Live-`EditNode`-Instanz (`JackTreeModel.buildSubtree` Zeile 266: `new DefaultMutableTreeNode(editNode)`, `JackEditTree.handleUpdatedNode`: `setUserObject(editNode)`) — keine Kopie im Add-Pfad. Die birth-id wird in `EditTree.addChild` während `cmd.execute` gesetzt, wjj wendet das `CommandResult` erst danach an (`applyUndoRedoResult` via `invokeLater`), der Swing-Knoten sieht die ID also sofort. Undo/Redo ist stabil: `doAdd` aktualisiert `entry.snapshot = newNode.deepCopy(false)` nach dem Add, `EditNodeObject.deepCopy` kopiert die objektId, beim Redo greift `assignBirthWoodIds` nicht erneut (ID nicht leer). Alle wjj-Verbraucher (`DiffMarkBuilder`, `DiffViewController`, `JsonJackObjectTableModel`, `RerollIdsDialog`) lesen `getObjektId()` live von den EditNodes. `WoodUtils.deepCopy` (Clipboard/Drag) kopiert die ID mit — eingefügte Kopien behalten ihre ID, Duplikate meldet der `WoodLinkValidator` (`woodlink.duplicateId`). Dateien ohne Model-Descriptor bekommen keinen Typ und damit keine birth-id (entspricht PROTECTED).
