# Requirement: Layer-3 usage query as a fallback service over `LiteProject` (regex over masked raw texts)

- **Date:** 2026-12-22
- **Status:** done in jc 2026-12-22 (`LiteUsageQuery` + `LiteCompilationUnit.sourceText`, tests `LiteUsageQueryNGTest`, suite 438/438)
- **Priority:** low/medium — fallback only, not a replacement for typed references
- **Source:** rewisp `docs/JC-NACHBESTELLUNGEN.md` item 5 (requested 2026-12-21, specified 2026-12-22)

## Context
rewisp uses Spoon for typed usages (`find_references`, rename caller updates). When the Spoon
model cannot be built right now (broken intermediate state, lenient load), there is no usage
search at all. rewisp `search_source` is plain text search without semantics.

## Expected behavior
Query service over `LiteProject` (regex over raw texts):

- project-wide regex search over the raw texts, **comments and string literals masked out**
  (masking via `JavaLiteTokenizer`, analogous to rewisp `LiteEditSupport.maskLiteralsAndComments`)
- optional **import filter**: only files whose `LiteCompilationUnit.getImports()` resolves the
  given type (`LiteProject.resolveType(simpleName, unit)`)
- per hit: `file`, `line`, `offset`, matched text
- clearly labelled as a fallback: not a replacement for typed Spoon references

## API sketch
`LiteUsageQuery.search(LiteProject project, Pattern pattern, String optionalTypeImportFilter)`
-> `List<UsageHit(file, line, offset, matchedText)>`
