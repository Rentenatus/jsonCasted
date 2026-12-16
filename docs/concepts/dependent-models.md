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
- [x] Cross-Model-Typauflösung: **Clone-at-Import** umgesetzt (§11, done) — `importPublics` deep-clont PUBLIC-Typen + Hülle mit Origin EXTERNAL/DEEP_EXTERNAL in den Descriptor; Runtime-Fallback/`importedModels`/Ghost-Cache entfallen; Datei bleibt self-contained. Offen: wjj-Rendering der Origins (F6).
- [x] ID-Vergabe: Editor-seitig im Funnel `EditTree.addChild` (jce — deckt `AddNodeCommand`, Paste, Undo-of-Delete ab), writer-seitig in `ObjectWriteWalker.writeObjectProf`/`prefixedWoodId` (jc).
- [x] Validator `model.woodId.missingOnPublicType` (`PublicTypeWoodIdValidator`, jce, registriert in `CoreEditValidatorContributor`).
- [x] Visibility **erstmals testen** (`PublicTypeWoodIdNGTest`, jc: Default PROTECTED, asPublic, Writer-ID bei PUBLIC-Containment, INLINE/PREFIXED, Descriptor-Roundtrip). Export-Set entfernt.
- [x] Querverweise in `repositories.md`, `definitions.md`, `wood-id-notation.md`, `annotations.md`, wjj `project-imports.md`.
- [x] **Variante B (modell-level Import)** umgesetzt (§11.1, done): `importPublics` ohne `describe()`-Side-Effect — Origin auf `JsonType`-Ebene, `JsonModelCloner`, `imports` auf `JsonModel`, Lookup-Split `getJsonClass` (own-only) / `getDeepClass`. Entscheidung offen: Variante A (implementiert) vs. B (sauberer, jc-only Refactor).

## 10. Umsetzungsstand (develop, nicht committed)

- **Visibility auf Descriptor-Ebene**: `JsonTypeDescriptor.visibility` (null = PROTECTED-Default, nur explizites PUBLIC wird in die Beschreibungsdatei geschrieben), Meta-Modell-Feld in `JsonModelDescriptorDefinition` (`visibility` als Enum `JsonTypeVisibility`, inkl. `getByName` am Enum für den Parser), Propagation über `JsonClass/JsonInterface.describeHead`.
- **ID bei Geburt, Editor (jce)**: `EditTree.addChild` ruft `assignBirthWoodIds` nach der Typzuordnung und vor `registerWoodLinks` auf — PUBLIC-Objekt ohne ID bekommt `max(numeric ids in linking set) + 1`.
- **ID bei Geburt, Writer (jc)**: `ObjectWriteWalker.writeObjectProf` schreibt `_woodObjectId` auch für owned/containment-Kinder, wenn der Typ PUBLIC ist (INLINE bleibt explizit identitätslos; PREFIXED schreibt den Prefix auch für PUBLIC-Containment). Record wird spätestens via `DefinitionsContext.getOrCreate` angelegt.
- **Validator (jce)**: `PublicTypeWoodIdValidator` mit CODE `model.woodId.missingOnPublicType` (ERROR), registriert in `CoreEditValidatorContributor`.
- **Model-Imports (jc, Stand vor Revision §11):** Live-Ansatz mit `importedModels`-Fallback + Ghosts (in §11 durch Clone-at-Import abgelöst). Beachte: visibility wird beim Descriptor-Build (describeHead) snapshotted — `asPublic()` vor dem ersten `getOrCreateDescriptor()` setzen.
- **Tests**: jc `PublicTypeWoodIdNGTest` (8), jce `PublicTypeBirthIdNGTest` (5), jc `ModelImportsNGTest` (5: PUBLIC-Fallback, PROTECTED unsichtbar, Shadowing, Zyklen, Datei-Roundtrip), jc `ExternalGhostNGTest` (4), jce `ExternalTypeEmbeddingNGTest` (2). Suiten: jc 276/276, jce 296/296, wjj 313/313 (0 Failures).

## 11. Externe Typen — Clone-at-Import (Snapshot), Origin-Key OWN / EXTERNAL / DEEP_EXTERNAL

**Architekturentscheid (Revision nach Review):** Der frühere Live-Ansatz (Runtime-Fallback auf `importedModels` + Ghost-Views, die A bei jedem Laden braucht) wird abgelöst durch **Clone-at-Import**: `importPublics(A)` klont die PUBLIC-Typen von A **einmalig und deep** in das Modell B. Danach ist A unwichtig — B's model.json enthält die geklonten Typen und ist self-contained (Snapshot-Semantik wie ein Maven-Artefakt). Das `imports`-Feld bleibt als reine Provenienz („kam aus modelA“) serialisiert; ein fehlendes A zur Laufzeit ist kein unresolved-Fall mehr, weil nichts zur Laufzeit aus A gelesen wird.

**Origin-Key** (ersetzt das Boolean `external` auf `JsonTypeDescriptor`): `JsonTypeOrigin { OWN, EXTERNAL, DEEP_EXTERNAL }`, serialisiert als String, Default OWN (null) wird nicht geschrieben. `JsonTypeOrigin` und `JsonTypeVisibility` implementieren analog `JsonNodeType` das `JsonEnumTemplate` (VALUES, name/literal, `getByName`/`getLiteralToName`); registriert in der Meta-Modell-Definition via `newJsonEnumByName(X.class, X.VALUES)`.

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

**Umsetzung (done, Variante B §11.1):** Der Deep-Clone läuft auf **Modell-Ebene**: `JsonModel.importPublics` zeichnet `imports` auf dem Modell auf und `JsonModelCloner.importPublicTypes` deep-clont via `JsonModelCloner` in `classes` (Origin auf `JsonType`/`JsonClass`/`JsonInter`, `describeHead`/`describeHeadInterface` tragen `withOrigin` in den Descriptor). `importPublics` generiert **keinen** Descriptor mehr (`peekDescriptor()` bleibt null); erst `describe()`/`generateDescription` baut die Description inkl. Klonen + `imports`. Lookups gesplittet: `getJsonClass`/`getJsonInter`/`getEndsWith` own-only (External-Klone → null), `getDeepClass`/`getDeepInter` ungefiltert. Descriptor-Level-Cloner (`JsonModelDescriptor.importPublicTypesFrom`/`cloneTypeDeep`/`cloneFieldsDeep`) entfernt. Guard auch auf Modell-Ebene: `JsonClass.construct` verweigert externe Klone. Suiten: jc 282/282 (inkl. `ModelLevelImportNGTest`, 6 Tests: kein describe-Side-Effect, späte Modell-Edits sichtbar, Lookup-Split, Feld-Remapping, construct-Guard, Provenienz), jce 297/297, wjj 313/314 (1 env-skip). Guards prüfen `JsonTypeOrigin.isExternal(descriptor.getOrigin())` am Descriptor (`BuilderService` am Methodenanfang von buildObject/buildList/buildValue, jce: `assignBirthWoodIds`, `PublicTypeWoodIdValidator`, `ExternalTypeEmbeddingValidator` — `isExternal()` ist Delegate auf origin). Tests: `ModelImportsNGTest` (6: EXTERNAL-Klon deep, DEEP_EXTERNAL-Hülle, Shadowing, kein Re-Export, Datei-Roundtrip self-contained, Class-Lookup own-only), `ExternalCloneNGTest` (3: Builder-Verbot hart+lenient, Origin-Roundtrip). Suiten: jc 276/276, jce 297/297, wjj 314/314.

### 11.1 Variante B — Modell-level Import (Import ohne Description-Side-Effect) — umgesetzt (done)

**Motivation:** In Variante A (umgesetzt, siehe oben) hat `importPublics(A)` eine Nebenwirkung: es ruft `getOrCreateDescriptor()` auf **beiden** Modellen auf, d. h. `describe()` läuft sofort und der Descriptor wird dauerhaft gecached (`descriptor = context`; es gibt keine Invalidation bei `addClass`/`addField`). Das Modell wird also zum Import-Zeitpunkt gefreezed — spätere Java-seitige Modell-Änderungen (`addField` usw.) landen nicht mehr in der Description. Gewünscht ist: `importPublics` ist eine **reine Modell-Operation** (`addClass(PUBLIC.deepCopy())` auf `classes`-Ebene), und eine Description entsteht erst, wenn der Benutzer explizit `describe()`/`generateDescription` ruft.

**Schritt 1 — Origin auf die Modell-Ebene heben:** `JsonTypeOrigin origin` als Feld auf `JsonType` (Interface-Methoden `getOrigin`/`setOrigin`), implementiert in `JsonClass` und `JsonInter` (Default `null` = OWN, wird nicht serialisiert). `JsonClass.describeHead` kopiert es analog zu `withVisibility(...)` per `.withOrigin(getOrigin())` in den Descriptor — das Meta-Modell braucht keine Änderung (Feld `origin` existiert dort bereits). Damit trägt der Klon seinen Origin auf Modell-Ebene und `describe()` schreibt/liest ihn konsistent.

**Schritt 2 — Zyklussicherer Deep-Cloner für Modellklassen:** neue Klasse (z. B. `JsonModelCloner` in `model/item`): `cloneClassDeep(JsonClass src, Map<String,JsonClass> cache)` — kopiert Felder/Ctor-Params (deren `JsonType`-Referenzen werden über die Cache/Map cName→Klon auf die Klone umgebogen), Annotationen, Parent, Implementoren, Visibility; **Builder wird nicht kopiert** (externe Typen werden nie gebaut). Zyklusfest über Cache vor Rekursion. `JsonItemCloner` (io/convertservice) clont Items, nicht Modellklassen — andere Ebene, nicht wiederverwendbar.

**Schritt 3 — `imports` auf `JsonModel`:** Feld `List<String> imports` + `addImport` auf `JsonModel` (Provenienz); `describe()` schreibt es via `context.setImports(imports)` in den Descriptor. Der Descriptor behält `setImports` nur für das Datei-Parsing (Roundtrip); Source of Truth ist das Modell.

**Schritt 4 — `importPublics` ohne `describe()`:**
```java
public JsonModel importPublics(JsonModel other) {
    addImport(other.getmName());
    for (JsonClass t : other.getClassesList()) {          // nur origin == OWN, nur PUBLIC
        if (t.getOrigin() == null && JsonTypeVisibility.isPublic(t.getVisibility())
                && !classes.containsKey(t.getcName())) { // Shadowing
            cloneDeepIntoThis(other, t, JsonTypeOrigin.EXTERNAL);
        }
    }
    return this;                                          // kein getOrCreateDescriptor()!
}
```
`cloneDeepIntoThis` registriert den Klon in `classes` und klont die transitive Hülle der Feldtypen mit (PUBLIC in A → EXTERNAL, PROTECTED in A → DEEP_EXTERNAL). Re-Export-Schutz bleibt: nur `origin == OWN` wird aus A gezogen.

**Konsequenzen / neue Pflichten:**
- **Lookup-Split:** `getJsonClass(name)` ist heute direkter `classes`-Lookup und würde nach Variante B auch Klone finden. Entweder Filter auf `origin == OWN` (own-only bleibt erhalten) **oder** ungefiltert + Guard auf jedem Baupfad. Empfohlen: `getJsonClass` filtert own-only, neue `getDeepClass(name)` liefert auch EXTERNAL/DEEP_EXTERNAL (Writer `_woodLink`-Auflösung, jce-Typzuweisung) — `getDeepClass` ist damit **nicht mehr YAGNI**, sondern fester Bestandteil. Alle `getJsonClass`-Aufrufer müssen auditiert werden, damit kein Pfad externe Typen baut.
- **Builder-Verbot zweistufig:** nach `describe()` feuert der bestehende Descriptor-Guard (`BuilderService`, origin != OWN) mit guter Meldung; vor `describe()` (reiner Runtime-Pfad über `classes`) greift der own-only-Filter — `getJsonClass` liefert `null`, Build schlägt als „unknown type“ fehl. Akzeptabel, aber die Fehlermeldung ist weniger präzise.
- **`describe()` nimmt Klone automatisch mit auf:** Klone liegen in `classes`, `describeHead` trägt `origin` in den Descriptor, `describeDependencies` sieht `isDescribed() == true` — kein Sonderfall mehr in `JsonClass`/`JsonMap` (die heute dort nicht mehr nötig sind, siehe Cleanup). jce/wjj konsumieren unverändert den Descriptor — **keine Änderungen in jce/wjj nötig**, alle Guards lesen weiterhin Descriptor-Origin.
- **Freeze-Problem gelöst:** `describe()` wird erst beim expliziten Aufruf ausgeführt und sieht alle Modell-Änderungen. (Der Descriptor-Cache selbst bleibt — für Build-Time-Modelle akzeptiert; optional `describe(boolean force)`/Invalidation nachrüstbar.)

**Aufwand (Schätzung):** jc only — Origin auf `JsonType`/`JsonClass`/`JsonInter` (~30 Zeilen), `JsonModelCloner` (~120 Zeilen + Tests), `imports`-Feld + describe-Wiring (~20), `importPublics`-Rewrite (~40), Lookup-Split `getJsonClass`/`getDeepClass` (~20), `describeHead.withOrigin` (~5). Tests: `ModelImportsNGTest`/`ExternalCloneNGTest` auf Modell-Ebene umstellen + neu: *kein describe-Side-Effect* (Descriptor nach `importPublics` noch `null`), *spätes `describe()` enthält Klone mit Origin*, *Lookup-Split* (own-only vs deep), *Audit-Path* (Bauen eines Klons schlägt fehl). jce: keine Änderung erwartet. wjj: keine (F6-Rendering unverändert). Ca. 1 Tag inkl. Tests.

**Risiken:** (1) Lookup-Discipline — überall dort, wo `classes` direkt iteriert wird, sitzen plötzlich EXTERNAL-Klone drin („B's classes“ ist nicht mehr „own types“); jeder Verbraucher muss filtern. Das ist der Hauptnachteil gegenüber Variante A. (2) Doppelter Origin-Träger (Modell + Descriptor) — Kongruenz muss in Tests gesichert werden (Roundtrip). (3) Builder-Fehlermeldung vor `describe()` weniger spezifisch.

**Umgesetzt (Variante B adopted):** Der Import ist jetzt eine reine Modell-Operation. **Known limitation:** `JsonMap`-Typen werden beim Import noch nicht geklont (`IllegalArgumentException` in `JsonModelCloner`). Früheres: Variante B ist semantisch sauberer (Import = Modell-Operation, Description = expliziter Schritt) und der Aufwand konzentriert sich auf die jc-Modellschicht; jce/wjj bleiben unangetastet. Variante A (implementiert, Suiten grün) reicht, wenn Modelle nach dem Import nicht mehr per Java editiert werden. Umstieg = Refactor nur in jc, kein API-Bruch nach außen (jce/wjj-APIs bleiben).

**UI-/Swing-Ebene (wjj) geprüft (unabhängig vom Import-Mechanismus):** Die `DefaultMutableTreeNode` verpackt die Live-`EditNode`-Instanz (`JackTreeModel.buildSubtree`: `new DefaultMutableTreeNode(editNode)`), keine Kopie im Add-Pfad; birth-id landet während `cmd.execute`, wjj wendet das `CommandResult` danach an — Swing sieht die ID sofort; Undo/Redo stabil über Snapshot. Alle wjj-Verbraucher lesen `getObjektId()` live.
