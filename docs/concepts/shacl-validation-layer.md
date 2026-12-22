# Concept: SHACL Shapes as an Additional Validation Layer (Lane D)

**Status:** idea / analysis stage — not implemented. Grounded in SHACL 1.2 (W3C 2025/26: SPARQL-based
constraints, property paths at `sh:path`, `sh:ShapeClass`, clean Core/SPARQL split, alignment with
RDF 1.2 / SPARQL 1.2) and the KG tooling landscape (SHACL as the standard validation language;
"validate early" is the consensus recommendation).

## 1. Motivation

jc validation today is code: Lane A (`ValidatorContributor` on `JsonModel`/POJO) and Lane C
(`DescriptorValidationRunner` on `JsonModelDescriptor`), plus the planned Validator-RK as a JSON rule
tree (`validation.md` §9). A **declarative SHACL layer** adds: standard interoperability (external tools
can validate our model descriptions), SPARQL as a powerful rule language, and profiling (which rules
apply to which bundle). SHACL is conceptually the standardized sibling of our Validator-RK.

## 2. Content

- **Export:** `JsonModelDescriptor` → RDF/OWL ontology (types as `owl:Class`, fields as
  `owl:DatatypeProperty`/`ObjectProperty`, visibility/origin as annotations, repo tree as structure);
  instances → RDF data graph. Wood ids become IRIs under a project namespace (replaces local
  `file::id` for exchange; locally we keep wood ids).
- **Shapes:** domain rules as SHACL shapes (e.g. "a strategy must implement an OWN M2 interface",
  "generators map: one key never serves both levels" — currently `GeneratorLevelRulesValidator` in
  code). SHACL 1.2 property paths let us express tree-shaped rules (`sh:path` over `CONTAINS`/`HAS_ITEM`).
- **Lane D:** a `ShaclValidationRunner` next to Lane A/C: runs the shapes, maps `sh:Violation` results
  back to our `Diagnostic`/`Severity` model (code mapping table), so wjj markers
  (`ValidationMarkerBridge`) work unchanged. Lane C stays authoritative for boot-critical invariants;
  **Lane D is additional and non-authoritative** — no dual truth: on disagreement, Lane A/C wins and
  the SHACL result is reported as a separate diagnostic.
- **Round trip (optional later):** author shapes in wjj as JSON (Validator-RK idea), export to SHACL
  for external tools; import external SHACL into Lane D.

## 3. What already exists / what is new

- Exists: three validation lanes + marker bridge (wjj), `DescriptorValidatorContributor` API,
  `CoreDescriptorValidatorContributor` incl. `GeneratorLevelRulesValidator`, the Validator-RK
  decision (§9), wood-id/link model that maps naturally to IRIs.
- New: descriptor→RDF exporter, instance→RDF exporter, Lane D runner + diagnostic mapping,
  SHACL↔our-rule-code mapping, IRI namespace scheme.

## 4. Risks / non-goals

- **No dual truth:** Lane A/C (code) remain the hard gates; Lane D is advisory/interop. Document the
  precedence explicitly.
- **Fidelity:** RDF export must be loss-free enough to map violations back to nodes (keep wood ids
  as `owl:Annotation` or IRI fragment — reification pitfalls of RDF are a known trap).
- **Dependency:** a SHACL engine (Apache Jena) would be a new runtime dependency — phase 1 can be
  export-only (we *emit* SHACL for external tools) and run Lane D only when the engine is present
  (whitebox: optional dependency, like the LLM backend).
- Non-goal: replacing the Java validators or the Validator-RK; SHACL is the exchange/standard layer.

## 5. Cross-references

- `docs/concepts/validation.md` (§4 lanes, §8 status, §9 Validator-RK decision)
- `docs/concepts/definitions.md`, `wood-id-notation.md` (identity → IRI mapping)
- wjj `docs/concepts/validation-markers.md`, `kg-projection.md`
- harnes `docs/concepts/harness-kg-memory.md` (validator-gated rule promotion)

## 6. Open questions

- Emit-only vs. also-run (Jena optional dependency) in phase 1?
- IRI namespace scheme for wood ids (`file::id` → `wood://<project>/<file>#<id>`)?
- Which rules first as shapes: generation-level disjointness, strategy `implements` OWN-only, dangling links?

## 7. References (standards & research, 2025–2026)

- SHACL 1.2 Core (W3C WD 2025-03-18) — https://www.w3.org/TR/2025/WD-shacl12-core-20250318/
- SHACL 1.2 SPARQL-Related Features (W3C) — https://www.w3.org/TR/shacl12-sparql/
- SHACL 1.2 Overview — https://w3c.github.io/data-shapes/shacl12-overview/
- SHACL 1.2 Profiling — https://www.w3.org/TR/shacl12-profiling/
- W3C TAG design review of SHACL 1.2 Core — https://tag-github-bot.w3.org/gh/w3ctag/design-reviews/1166
- "Knowledge Graphs and the Semantic Web: RDF, OWL, SPARQL, and SHACL" — https://shirokoff.ca/blog/knowledge-graphs-semantic-web
