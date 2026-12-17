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
- [x] Cross-Model-Typauflösung: **Clone-at-Import, modell-level** umgesetzt (§11, done) — `importPublics` deep-clont PUBLIC-Typen + Hülle mit Origin EXTERNAL/DEEP_EXTERNAL in `classes` (kein Descriptor-Side-Effect); Datei bleibt self-contained. F6 umgesetzt (done): Modell-Sicht only — wjj rendert EXTERNAL/DEEP_EXTERNAL-Typ-Einträge mit Link-Türkis (`JsonJackTreeCellRenderer.hasExternalOrigin`, letzte Priorität nach Fehler/Warnung); Instanz-Sicht braucht nichts zusätzlich (Link-Stubs sind bereits türkis). Advisor (jce `HardEditAdvisor`): DEEP_EXTERNAL-Felder werden gar nicht angeboten, EXTERNAL nur als Reference/Link-Stub.
- [x] ID-Vergabe: Editor-seitig im Funnel `EditTree.addChild` (jce — deckt `AddNodeCommand`, Paste, Undo-of-Delete ab), writer-seitig in `ObjectWriteWalker.writeObjectProf`/`prefixedWoodId` (jc).
- [x] Validator `model.woodId.missingOnPublicType` (`PublicTypeWoodIdValidator`, jce, registriert in `CoreEditValidatorContributor`).
- [x] Visibility **erstmals testen** (`PublicTypeWoodIdNGTest`, jc: Default PROTECTED, asPublic, Writer-ID bei PUBLIC-Containment, INLINE/PREFIXED, Descriptor-Roundtrip). Export-Set entfernt.
- [x] Querverweise in `repositories.md`, `definitions.md`, `wood-id-notation.md`, `annotations.md`, wjj `project-imports.md`.
- [x] **Modell-level Import** umgesetzt (§11, done): `importPublics` ohne `describe()`-Side-Effect — Origin auf `JsonType`-Ebene, `JsonModelCloner`, `imports` auf `JsonModel`, Lookup-Split `getJsonClass` (own-only) / `getDeepClass`.

## 10. Umsetzungsstand (develop, nicht committed)

- **Visibility auf Descriptor-Ebene**: `JsonTypeDescriptor.visibility` (null = PROTECTED-Default, nur explizites PUBLIC wird in die Beschreibungsdatei geschrieben), Meta-Modell-Feld in `JsonModelDescriptorDefinition` (`visibility` als Enum `JsonTypeVisibility`, inkl. `getByName` am Enum für den Parser), Propagation über `JsonClass/JsonInterface.describeHead`.
- **ID bei Geburt, Editor (jce)**: `EditTree.addChild` ruft `assignBirthWoodIds` nach der Typzuordnung und vor `registerWoodLinks` auf — PUBLIC-Objekt ohne ID bekommt `max(numeric ids in linking set) + 1`.
- **ID bei Geburt, Writer (jc)**: `ObjectWriteWalker.writeObjectProf` schreibt `_woodObjectId` auch für owned/containment-Kinder, wenn der Typ PUBLIC ist (INLINE bleibt explizit identitätslos; PREFIXED schreibt den Prefix auch für PUBLIC-Containment). Record wird spätestens via `DefinitionsContext.getOrCreate` angelegt.
- **Validator (jce)**: `PublicTypeWoodIdValidator` mit CODE `model.woodId.missingOnPublicType` (ERROR), registriert in `CoreEditValidatorContributor`.
- **Model-Imports (jc, §11):** Clone-at-Import auf Modell-Ebene (`JsonModelCloner`); `imports`-Provenienz auf `JsonModel`, von `describe()` in den Descriptor geschrieben. Beachte: `asPublic()` vor dem Import setzen — der Import liest die aktuelle Visibility des Quellmodells.
- **Tests**: jc `PublicTypeWoodIdNGTest` (8), jce `PublicTypeBirthIdNGTest` (5), jc `ModelImportsNGTest` (6), jc `ModelLevelImportNGTest` (6), jc `ExternalCloneNGTest` (3), jce `ExternalTypeEmbeddingNGTest` (2). Suiten: jc 282/282, jce 297/297, wjj 313/313 (1 env-skip).

## 11. Externe Typen — Clone-at-Import (modell-level), Origin-Key OWN / EXTERNAL / DEEP_EXTERNAL

**Architekturentscheid:** **Clone-at-Import auf Modell-Ebene** (frühere Varianten — Live-Runtime-Fallback mit Ghost-Views und Descriptor-level-Clone — wurden verworfen, siehe Git-Historie): `importPublics(A)` ist eine **reine Modell-Operation** und deep-clont A's PUBLIC-Typen einmalig in B's `classes` — ohne Descriptor zu generieren. Erst ein explizites `describe()`/`generateDescription` baut die Description inkl. Klonen. Danach ist A unwichtig — B's model.json enthält die Klone und ist self-contained (Snapshot-Semantik wie ein Maven-Artefakt). Das `imports`-Feld bleibt als reine Provenienz („kam aus modelA“) serialisiert; ein fehlendes A zur Laufzeit ist kein unresolved-Fall, weil nichts zur Laufzeit aus A gelesen wird.

**Origin-Key** (ersetzt das Boolean `external` auf `JsonTypeDescriptor`): `JsonTypeOrigin { OWN, EXTERNAL, DEEP_EXTERNAL }`, serialisiert als String, Default OWN (null) wird nicht geschrieben. `JsonTypeOrigin` und `JsonTypeVisibility` implementieren analog `JsonNodeType` das `JsonEnumTemplate` (VALUES, name/literal, `getByName`/`getLiteralToName`); registriert in der Meta-Modell-Definition via `newJsonEnumByName(X.class, X.VALUES)`.

| Origin | Bedeutung | Regeln in B |
|---|---|---|
| `OWN` | eigener Typ des Modells (Default) | normal: baubar, PUBLIC-Regeln (birth-id etc.) greifen |
| `EXTERNAL` | Klon eines Typs, der in A **PUBLIC** war (direkter Import oder PUBLIC in der transitiven Hülle) | Struktur sichtbar; **nie baubar** (Builder-Verbot), keine birth-id, kein missing-id-Fehler, Embedding-Warnung; **nicht re-exportierbar** |
| `DEEP_EXTERNAL` | Klon eines Typs, der mitgekommen ist (transitive Hülle eines EXTERNAL-Typs), in A aber **PROTECTED** war (z. B. Basistein in Tarif's Feldern) | rein strukturell: nie baubar, nicht re-exportierbar, wird im Editor nicht als Feldtyp für eigene Klassen angeboten |

**Import-Modus:** `importPublics(A)` = `importPublics(A, ImportMode.SURFACE_ONLY)` — **SURFACE_ONLY ist Default**: Felder, deren Typ DEEP_EXTERNAL würde (PROTECTED in der Quelle) und die das Ziel nicht bereits hostet, werden gekappt und der Typ gar nicht geklont (`JsonModelCloner.isCuttable`). `ImportMode.FULL` klont die volle transitive Hülle. Felder auf Typen, die das Ziel bereits hostet (own oder EXTERNAL aus anderem Import), bleiben in beiden Modi erhalten und remappen auf den gehosteten Eintrag.

**Cleanup nach FULL-Import:** `JsonModel.cleanUpExternals()` (vor `describe()`) entfernt nachträglich die gesamte DEEP_EXTERNAL-Hülle: alle Felder/Ctor-Params/Parent/Implementoren, die auf DEEP_EXTERNAL zeigen, werden gekappt, dann die DEEP_EXTERNAL-Typen selbst aus `classes`/`interfaces` entfernt (`JsonModelCloner.cleanUpExternals`). EXTERNAL-Einträge bleiben stehen. Damit kann derselbe Import FULL (volle Struktur) oder nach Cleanup SURFACE_ONLY-äquivalent sein.

**Clone-Regeln:** `importPublics(A)` deep-clont A's eigene PUBLIC-Typen **plus die transitive Hülle ihrer Feldtypen** (Felder, Ctor-Params, Annotationen, Parent) in B's `classes`; `describe()` trägt sie von dort per `describeHead.withOrigin` in den Descriptor.

1. **Origin überbügelt Visibility:** Ein Klon bekommt immer `visibility=PROTECTED` — nie PUBLIC. Damit kapselt B A, und C (importiert B) kennt A nicht: A's Typen sind in C höchstens DEEP_EXTERNAL (Hülle), nie re-exportierbar. (`originOf` liest die Visibility der Quelle: OWN+PUBLIC → EXTERNAL, sonst DEEP_EXTERNAL.)
2. **Bereits gehostete Klassen werden akzeptiert, nie überklont:** Ist ein Typ im Ziel schon vorhanden (own **oder** EXTERNAL aus einem anderen Import), wird der vorhandene Eintrag genommen (`remapType`/`cloneClassDeep`: Ziel zuerst, dann Cache). Re-Export-Schutz: `importPublics` klont nur Top-Level-Typen mit Origin `OWN` — Klone (EXTERNAL/DEEP_EXTERNAL) werden nicht weitergereicht.

**Was bleibt:**
- **Bau-Verbot**: `BuilderService.buildObject/buildList/buildValue` verweigern `origin != OWN` (immer harter Fehler, `externalTypeException` unabhängig von `throwClassEx`) — B baut Tarif nie, Phase 2 hängt die fertige A-Instanz aus der id→Object-Map ein (`_woodLink: "a::id"`).
- **PUBLIC-Regeln greifen nicht auf EXTERNAL/DEEP_EXTERNAL** (Review-Fix F2/F3): `EditTree.assignBirthWoodIds` und `PublicTypeWoodIdValidator` schließen `origin != OWN` aus, ebenso Link-Stubs (`isLinkReference`).
- **Editor (F6, done)**: `ExternalTypeEmbeddingValidator` (jce, CODE `model.externalType.embedded`, WARNING) prüft `origin != OWN`. wjj rendert EXTERNAL/DEEP_EXTERNAL-Typ-Einträge in der Modell-Ansicht mit dem **Link-Türkis** (`JsonJackTreeCellRenderer`: `hasExternalOrigin` + link color als special, letzte Priorität nach Status); Advisor (`HardEditAdvisor.addChildProposalForField`): DEEP_EXTERNAL-Felder gar nicht angeboten, EXTERNAL nur als Reference/Link-Stub. Instanz-Sicht: Link-Stubs sind bereits türkis, kein Zusatz nötig. Tests: jce `HardEditAdvisorExternalNGTest`, wjj `F6OriginRenderNGTest`.
- **Drift-Hinweis**: Klone sind Schnappschüsse — ändert sich A später, sieht B das nicht. Akzeptiert für Build-Time-Modelle; Provenienz über `imports`, Vergleich über Reroll/Diff.
- **Zwei Sichten konsistent** (§5): In B sind EXTERNAL-Typen Klone mit Struktur; Instanzen kommen ausschließlich per Link aus A's bereits deserialisiertem Bestand (id→Object-Map).

**Umsetzung (done):** Der Deep-Clone läuft auf **Modell-Ebene**: `JsonModel.importPublics` zeichnet `imports` auf dem Modell auf und `JsonModelCloner.importPublicTypes` deep-clont in `classes` (Origin auf `JsonType`/`JsonClass`/`JsonInterface`, `describeHead`/`describeHeadInterface` tragen `withOrigin` in den Descriptor). `importPublics` generiert **keinen** Descriptor (`peekDescriptor()` bleibt null); erst `describe()`/`generateDescription` baut die Description inkl. Klonen + `imports`. Lookup-Split: `getJsonClass`/`getJsonInter`/`getEndsWith` own-only (External-Klone → null), `getDeepClass`/`getDeepInter` ungefiltert. Guard auf beiden Ebenen: `JsonClass.construct` (Modell) und `BuilderService.buildObject/buildList/buildValue` (Descriptor, am Methodenanfang, immer harter Fehler) verweigern externe Klone. jce-Guards (`assignBirthWoodIds`, `PublicTypeWoodIdValidator`, `ExternalTypeEmbeddingValidator`) lesen `JsonTypeOrigin.isExternal(descriptor.getOrigin())`. Tests: `ModelImportsNGTest` (6), `ModelLevelImportNGTest` (6: kein describe-Side-Effect, späte Modell-Edits sichtbar, Lookup-Split, Feld-Remapping, construct-Guard, Provenienz), `ExternalCloneNGTest` (3). Suiten: jc 282/282, jce 297/297, wjj 313/313 (1 env-skip). **Known limitation:** `JsonMap`-Typen werden beim Import noch nicht geklont (`IllegalArgumentException` in `JsonModelCloner`).

### 11.1 Design: Import ist eine reine Modell-Operation (kein Description-Side-Effect)

**Regel:** `importPublics` ist eine **reine Modell-Operation** (`addClass(PUBLIC.deepCopy())` auf `classes`-Ebene) — es generiert **keinen** Descriptor. Eine Description entsteht erst, wenn der Benutzer explizit `describe()`/`generateDescription` ruft; dann landen alle Modell-Änderungen (auch spätere `addField`s) in der Description, es gibt keinen Freeze zum Import-Zeitpunkt.

**Schritt 1 — Origin auf die Modell-Ebene heben:** `JsonTypeOrigin origin` als Feld auf `JsonType` (Interface-Methoden `getOrigin`/`setOrigin`), implementiert in `JsonClass` und `JsonInter` (Default `null` = OWN, wird nicht serialisiert). `JsonClass.describeHead` kopiert es analog zu `withVisibility(...)` per `.withOrigin(getOrigin())` in den Descriptor — das Meta-Modell braucht keine Änderung (Feld `origin` existiert dort bereits). Damit trägt der Klon seinen Origin auf Modell-Ebene und `describe()` schreibt/liest ihn konsistent.

**Schritt 2 — Zyklussicherer Deep-Cloner für Modellklassen:** neue Klasse (z. B. `JsonModelCloner` in `model/item`): `cloneClassDeep(JsonClass src, Map<String,JsonClass> cache)` — kopiert Felder/Ctor-Params (deren `JsonType`-Referenzen werden über die Cache/Map cName→Klon auf die Klone umgebogen), Annotationen, Parent, Implementoren, Visibility; der Builder-Referenz wird mitgenommen (für permittedValues), aber `JsonClass.construct` verweigert externe Klone — sie werden nie gebaut. Zyklusfest über Cache vor Rekursion. `JsonItemCloner` (io/convertservice) clont Items, nicht Modellklassen — andere Ebene, nicht wiederverwendbar.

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
- **Lookup-Split:** Da Klone in `classes` liegen, filtert `getJsonClass`/`getJsonInter`/`getEndsWith` auf `origin == OWN` (own-only), `getDeepClass`/`getDeepInter` liefern auch EXTERNAL/DEEP_EXTERNAL (Writer `_woodLink`-Auflösung, jce-Typzuweisung). Alle `getJsonClass`-Aufrufer sind auditiert, damit kein Pfad externe Typen baut.
- **Builder-Verbot zweistufig:** nach `describe()` feuert der bestehende Descriptor-Guard (`BuilderService`, origin != OWN) mit guter Meldung; vor `describe()` (reiner Runtime-Pfad über `classes`) greift der own-only-Filter — `getJsonClass` liefert `null`, Build schlägt als „unknown type“ fehl. Akzeptabel, aber die Fehlermeldung ist weniger präzise.
- **`describe()` nimmt Klone automatisch mit auf:** Klone liegen in `classes`, `describeHead` trägt `origin` in den Descriptor, `describeDependencies` sieht `isDescribed() == true` — kein Sonderfall mehr in `JsonClass`/`JsonMap` (die heute dort nicht mehr nötig sind, siehe Cleanup). jce/wjj konsumieren unverändert den Descriptor — **keine Änderungen in jce/wjj nötig**, alle Guards lesen weiterhin Descriptor-Origin.
- **Freeze-Problem gelöst:** `describe()` wird erst beim expliziten Aufruf ausgeführt und sieht alle Modell-Änderungen. (Der Descriptor-Cache selbst bleibt — für Build-Time-Modelle akzeptiert; optional `describe(boolean force)`/Invalidation nachrüstbar.)

**UI-/Swing-Ebene (wjj) geprüft (unabhängig vom Import-Mechanismus):** Die `DefaultMutableTreeNode` verpackt die Live-`EditNode`-Instanz (`JackTreeModel.buildSubtree`: `new DefaultMutableTreeNode(editNode)`), keine Kopie im Add-Pfad; birth-id landet während `cmd.execute`, wjj wendet das `CommandResult` danach an — Swing sieht die ID sofort; Undo/Redo stabil über Snapshot. Alle wjj-Verbraucher lesen `getObjektId()` live.
