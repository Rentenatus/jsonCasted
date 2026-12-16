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

`JsonTypeVisibility` (jc, `model/JsonTypeVisibility.java`) sitzt an jedem `JsonType` (`getVisibility()`, `asPublic()`, `asProtected()`); konsumiert wird sie vom Clone-at-Import (`importPublics` + Origin-Key, §11) und der Descriptor-Visibility. Das frühere Export-Set von `JsonModel` wurde als obsolet entfernt.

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
3. **Cross-Model-Typauflösung (Clone-at-Import, §11)**: `importPublics(A)` deep-clont A's PUBLIC-Typen plus transitive Hülle einmalig nach B (Origin EXTERNAL/DEEP_EXTERNAL, persistiert in B's model.json). Danach ist A unwichtig — B ist self-contained.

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
- [~] Cross-Model-Typauflösung: Umstellung von Live-Fallback (Ghosts) auf **Clone-at-Import** beschlossen (§11) — Code-Umstellung folgt: `importPublics` deep-clont PUBLIC-Typen + Hülle mit Origin EXTERNAL/DEEP_EXTERNAL; Runtime-Fallback/`importedModels`/Ghost-Cache entfallen; kein file-seitiges Wiring nötig. Offen: wjj-Rendering der Origins (F6).
- [x] ID-Vergabe: Editor-seitig im Funnel `EditTree.addChild` (jce — deckt `AddNodeCommand`, Paste, Undo-of-Delete ab), writer-seitig in `ObjectWriteWalker.writeObjectProf`/`prefixedWoodId` (jc).
- [x] Validator `model.woodId.missingOnPublicType` (`PublicTypeWoodIdValidator`, jce, registriert in `CoreEditValidatorContributor`).
- [x] Visibility **erstmals testen** (`PublicTypeWoodIdNGTest`, jc: Default PROTECTED, asPublic, Writer-ID bei PUBLIC-Containment, INLINE/PREFIXED, Descriptor-Roundtrip). Export-Set entfernt.
- [x] Querverweise in `repositories.md`, `definitions.md`, `wood-id-notation.md`, `annotations.md`, wjj `project-imports.md`.

## 10. Umsetzungsstand (develop, nicht committed)

- **Visibility auf Descriptor-Ebene**: `JsonTypeDescriptor.visibility` (null = PROTECTED-Default, nur explizites PUBLIC wird in die Beschreibungsdatei geschrieben), Meta-Modell-Feld in `JsonModelDescriptorDefinition` (`visibility` als Enum `JsonTypeVisibility`, inkl. `getByName` am Enum für den Parser), Propagation über `JsonClass/JsonInterface.describeHead`.
- **ID bei Geburt, Editor (jce)**: `EditTree.addChild` ruft `assignBirthWoodIds` nach der Typzuordnung und vor `registerWoodLinks` auf — PUBLIC-Objekt ohne ID bekommt `max(numeric ids in linking set) + 1`.
- **ID bei Geburt, Writer (jc)**: `ObjectWriteWalker.writeObjectProf` schreibt `_woodObjectId` auch für owned/containment-Kinder, wenn der Typ PUBLIC ist (INLINE bleibt explizit identitätslos; PREFIXED schreibt den Prefix auch für PUBLIC-Containment). Record wird spätestens via `DefinitionsContext.getOrCreate` angelegt.
- **Validator (jce)**: `PublicTypeWoodIdValidator` mit CODE `model.woodId.missingOnPublicType` (ERROR), registriert in `CoreEditValidatorContributor`.
- **Model-Imports (jc, Stand vor Revision §11):** Live-Ansatz mit `importedModels`-Fallback + Ghosts (in §11 durch Clone-at-Import abgelöst). Beachte: visibility wird beim Descriptor-Build (describeHead) snapshotted — `asPublic()` vor dem ersten `getOrCreateDescriptor()` setzen.
- **Tests**: jc `PublicTypeWoodIdNGTest` (8), jce `PublicTypeBirthIdNGTest` (5), jc `ModelImportsNGTest` (5: PUBLIC-Fallback, PROTECTED unsichtbar, Shadowing, Zyklen, Datei-Roundtrip), jc `ExternalGhostNGTest` (4), jce `ExternalTypeEmbeddingNGTest` (2). Suiten: jc 276/276, jce 296/296, wjj 313/313 (0 Failures).

## 11. Externe Typen — Clone-at-Import (Snapshot), Origin-Key OWN / EXTERNAL / DEEP_EXTERNAL

**Architekturentscheid (Revision nach Review):** Der frühere Live-Ansatz (Runtime-Fallback auf `importedModels` + Ghost-Views, die A bei jedem Laden braucht) wird abgelöst durch **Clone-at-Import**: `importPublics(A)` klont die PUBLIC-Typen von A **einmalig und deep** in das Modell B. Danach ist A unwichtig — B's model.json enthält die geklonten Typen und ist self-contained (Snapshot-Semantik wie ein Maven-Artefakt). Das `imports`-Feld bleibt als reine Provenienz („kam aus modelA“) serialisiert; ein fehlendes A zur Laufzeit ist kein unresolved-Fall mehr, weil nichts zur Laufzeit aus A gelesen wird.

**Origin-Key** (ersetzt das Boolean `external` auf `JsonTypeDescriptor`): `JsonTypeOrigin { OWN, EXTERNAL, DEEP_EXTERNAL }`, serialisiert als String, Default OWN (null) wird nicht geschrieben.

| Origin | Bedeutung | Regeln in B |
|---|---|---|
| `OWN` | eigener Typ des Modells (Default) | normal: baubar, PUBLIC-Regeln (birth-id etc.) greifen |
| `EXTERNAL` | Klon eines Typs, der in A **PUBLIC** war (direkter Import oder PUBLIC in der transitiven Hülle) | Struktur sichtbar; **nie baubar** (Builder-Verbot), keine birth-id, kein missing-id-Fehler, Embedding-Warnung; **nicht re-exportierbar** |
| `DEEP_EXTERNAL` | Klon eines Typs, der mitgekommen ist (transitive Hülle eines EXTERNAL-Typs), in A aber **PROTECTED** war (z. B. Basistein in Tarif's Feldern) | rein strukturell: nie baubar, nicht re-exportierbar, wird im Editor nicht als Feldtyp für eigene Klassen angeboten |

**Clone-Regel:** `importPublics(A)` deep-clont A's eigene PUBLIC-Typen **plus die transitive Hülle ihrer Feldtypen** (Felder, Ctor-Params, Annotationen, Parent) in B's `classes`/`describedTypes`. Origin der Klone: war der Typ in A PUBLIC → `EXTERNAL`, war er PROTECTED → `DEEP_EXTERNAL`. Re-Export-Schutz: `importPublics` klont nur Typen mit Origin `OWN` — Klone (EXTERNAL/DEEP_EXTERNAL) werden nicht weitergereicht.

**Was dadurch entfällt (Code-Phase):** der Runtime-Fallback (`getTypeResolved`-Importzweig, `importedModels`, visited-Sets, Ghost-Cache `externalGhosts`) — Lookups bleiben trivial own-only, weil die Klone eigene Einträge sind. `getJsonClass(Class)` braucht keinen Fallback mehr (F5 erledigt sich). Kein file-seitiges Wiring in wjj nötig — die Klone stehen mit `origin` direkt in B's model.json.

**Was bleibt:**
- **Bau-Verbot**: `BuilderService.buildObject/buildList/buildValue` verweigern `origin != OWN` (immer harter Fehler, `externalTypeException` unabhängig von `throwClassEx`) — B baut Tarif nie, Phase 2 hängt die fertige A-Instanz aus der id→Object-Map ein (`_woodLink: "a::id"`).
- **PUBLIC-Regeln greifen nicht auf EXTERNAL/DEEP_EXTERNAL** (Review-Fix F2/F3): `EditTree.assignBirthWoodIds` und `PublicTypeWoodIdValidator` schließen `origin != OWN` aus, ebenso Link-Stubs (`isLinkReference`).
- **Editor (F6)**: `ExternalTypeEmbeddingValidator` (jce, CODE `model.externalType.embedded`, WARNING) prüft `origin != OWN`; wjj rendert EXTERNAL/DEEP_EXTERNAL als solche (z. B. grau + Marker), der Advisor bietet EXTERNAL nur als Link-Stub an, DEEP_EXTERNAL gar nicht.
- **Drift-Hinweis**: Klone sind Schnappschüsse — ändert sich A später, sieht B das nicht. Akzeptiert für Build-Time-Modelle; Provenienz über `imports`, Vergleich über Reroll/Diff.
- **Zwei Sichten konsistent** (§5): In B sind EXTERNAL-Typen Klone mit Struktur; Instanzen kommen ausschließlich per Link aus A's bereits deserialisiertem Bestand (id→Object-Map).

**Umsetzungsschritte (Code-Phase):**
1. `JsonTypeOrigin`-Enum (jc) + `JsonTypeDescriptor.origin` (ersetzt `external`-Boolean) + Meta-Modell-Feld `origin` (Enum als String, null-default) + `getByName` am Enum.
2. Deep-Clone für `JsonClass`/`JsonInterface`/`JsonTypeDescriptor` (Felder, Ctor-Params, Annotationen, Parent, permittedValues) — analog `JsonItemCloner`, aber auf Modell-Ebene.
3. `JsonModel.importPublics(A)`: klone A's OWN+PUBLIC Typen + transitive Hülle, setze Origin je nach Visibility in A, `imports += A.getmName()`. `describe()`/Descriptor-Build: Klone sind normale Einträge (describeDependencies kopiert sie nicht erneut — sie sind bereits in `classes`).
4. Runtime-Fallback entfernen: `getTypeResolved`/`getJsonClass(key, visited)` wieder **direkter Lookup in `classes`** (F5-Fix von vorhin entfällt — Klone liegen in `classes`, der Class-Lookup findet sie direkt); `importedModels`/Ghost-Cache/`getTypeViaImports` entfernen. Lookups bleiben neutral und finden ALLE Einträge in `classes` (auch EXTERNAL/DEEP_EXTERNAL) — der Guard sitzt bei den Konsumenten: `origin != OWN` → null/Fehler (Builder, birth-id, Validatoren). Eine unge guardete Variante `getDeepClass` (liefert auch EXTERNAL/DEEP_EXTERNAL) wird erst angelegt, wenn ein konkreter Konsument sie braucht (z. B. Writer beim `_woodLink`-Serialisieren) — YAGNI.
5. Guards auf `origin != OWN` umstellen: `BuilderService` (statt `isOwnClass`), `EditTree.assignBirthWoodIds`, `PublicTypeWoodIdValidator`, `ExternalTypeEmbeddingValidator` (statt `isExternal()`).
6. Tests umstellen: `ModelImportsNGTest` (Klon statt Fallback: Tarif in B's typeNames mit origin EXTERNAL, Basistein DEEP_EXTERNAL, PROTECTED-nicht-exportierter Typ nicht geklont), `ExternalGhostNGTest` → Clone-Tests, `PublicTypeWoodIdNGTest` (unverändert), jce-Tests an `origin` anpassen.

**UI-/Swing-Ebene (wjj) geprüft (unabhängig vom Import-Mechanismus):** Die `DefaultMutableTreeNode` verpackt die Live-`EditNode`-Instanz (`JackTreeModel.buildSubtree`: `new DefaultMutableTreeNode(editNode)`), keine Kopie im Add-Pfad; birth-id landet während `cmd.execute`, wjj wendet das `CommandResult` danach an — Swing sieht die ID sofort; Undo/Redo stabil über Snapshot. Alle wjj-Verbraucher lesen `getObjektId()` live.
