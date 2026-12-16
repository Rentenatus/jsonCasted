# Konzept: Abhängige Modelle — Export/Import von PUBLIC-Typen und ID-Vergabe bei Geburt

**Status**: beschlossen (Diskussion 2026-12, develop-Phase — Bruch des PUBLIC-Defaults unkritisch, nur ein Modell nutzt das Export-Set produktiv; Export-Set war bis dato ohne Laufzeitkonsumenten und ungetestet).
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

`JsonTypeVisibility` (jc, `model/JsonTypeVisibility.java`) existiert bereits an jedem `JsonType` (`getVisibility()`, `asPublic()`, `asProtected()`), wird aber heute nur im Export-Set von `JsonModel` konsumiert (`addAllPublic*`, `addExportFrom`).

**Erweiterte Bedeutung (beschlossen):**

| Wert | Bedeutung |
|---|---|
| `PUBLIC` | Typ ist im Repo sichtbar, **in andere Modelle exportierbar** und **potentiell referenzierbar** — Instanzen dieses Typs bekommen bei Geburt eine wood-ID |
| `PROTECTED` | Nur für Submodule/Kind-Modelle sichtbar; nicht exportierbar, keine ID-Garantie |

**Default kippt auf `PROTECTED`** (`JsonClass.java:97,129` etc.): Nur explizit als PUBLIC gesetzte Typen (z. B. `Tarif`) verlassen das Modell. Bestehendes Verhalten bricht gezielt (develop-Phase, geringer Blast Radius).

Zwei Mechanismen sind zu unterscheiden (siehe auch §8):
- **Intra-Modell-Vererbung**: `newJsonReflect(clazz, parent)` / `JsonClass.addFromSuperclass(parent)` — Felder erben innerhalb eines Modells.
- **Inter-Modell-Export**: Export-Set + Import (dieses Konzept) — Typen werden zwischen Modellen geteilt.

## 4. Export/Import-Mechanik

1. **Export**: Basis-Modell A markiert `Tarif` per `asPublic()`. `addExportFrom(other)` / `addAllPublic*` stellen die PUBLIC-Typen in das Export-Set.
2. **Import**: Abhängiges Modell B deklariert die Abhängigkeit — neu im Descriptor: `JsonModelDescriptor.imports` (Liste von Modell-Referenzen, analog zu Bundle-`imports` in `CONCEPT_ProjectImports.md`). Damit ist B→A maschinenlesbar verbucht (Editor, Reroll, Diff, BAK sehen die Kette).
3. **Cross-Model-Typauflösung (fehlt heute)**: B löst Feldtypen zuerst in eigenen Klassen, dann in den importierten Modellen gegen deren PUBLIC-Exporte (aufgelöste Descriptoren inkl. Annotationen/editString). Ohne diesen Schritt bleibt `addExportFrom` ein Namenstrick ohne Wirkung.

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

- `definitions-konzept.md`: Definitions-Scope auf Objekt-Ebene (CONTAINMENT inline vs. Referenz) — orthogonal; wood-ID ist die Identität, `JsonDefinitions` der Ort.
- `repositories-konzept.md`: Repos mit `@allowedTypeKeys`; Visibility bleibt Typ-Ebene, allowedTypeKeys Repo-Ebene.
- `woodid-notation-konzept.md`: `<"id">`-Notation, ID-Vergabe-Politik am Feld (write-seitig, `DefinitionsContext`); §6 dieses Konzepts erweitert um „ID bei Geburt für PUBLIC".
- `CONCEPT_ProjectImports.md` (wjj): Bundle-Imports als Analogon für Modell-Imports (`JsonModelDescriptor.imports`).

## 9. Offene Punkte / TODO

- [ ] Default `PUBLIC`→`PROTECTED` in `JsonClass`/`JsonInterface`/`JsonUnknown` umstellen; Bestandsmodelle auf explizite `asPublic()` prüfen.
- [ ] `JsonModelDescriptor.imports`-Feld + Meta-Modell (`JsonModelDescriptorDefinition`) ergänzen.
- [ ] Cross-Model-Typauflösung in `JsonModel`/Builder (B löst gegen A.export auf).
- [ ] ID-Vergabe: `AddNodeCommand` (jce) + Writer (jc) implementieren.
- [ ] Validator `model.woodId.missingOnPublicType`.
- [ ] Export-Set/Visibility **erstmals testen** (heute komplett ungetestet).
- [ ] Querverweise in `repositories-konzept.md`, `definitions-konzept.md`, `woodid-notation-konzept.md`, `annotationen-konzept.md`, wjj `CONCEPT_ProjectImports.md`.
