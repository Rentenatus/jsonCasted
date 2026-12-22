# Concept: Java Lite Parse Model (`de.jare.javaparser.lite`) — signature-level, fault-tolerant Java parsing

**Status:** decided (2026-12-20). Implementation steps 1–9 done on `feature/repo-split-four-levels`, committed as `723b7c1` — see §8 for the step table and §9 for open items. jc suite 433/433.
Origin: rewisp `docs/ANFORDERUNG-rewisp-lite-parse-model.md` (REWRITE Lite, Layers 1–3 from
`Downloads/rewrite-lite-architektur.md`). The open point "which edit tools survive the signature
cut" is owned by the rewisp team and deliberately out of scope here.

## 1. Decision

A second, lightweight parse model for **Java signatures only** lives in its own package
`de.jare.javaparser.lite` (inside the jc artifact, so rewisp gets it via the jc dependency):

- **Layer 1 (brace mountains):** tokenizer with masking of string literals, char literals, text
  blocks and comments, then brace matching. Robust against syntax errors; deterministic heuristics
  first, stochastic candidates (LLM) only as a validated fallback — never in the standard path.
- **Layer 2 (signatures):** class/interface/enum/record/annotation declarations and their member
  signatures up to the opening brace, plus brace extents. **Method bodies are never parsed** — they
  are opaque `bodyRaw` blobs carried for printing only.
- **Layer 3 (usages):** regex search over the raw text — a query service, *not* part of the parse
  model.
- **Fault tolerance:** parse errors are **ERROR recovery nodes** in the tree (position, message, raw
  text of the defective section), not terminal exceptions. The parser returns a partial model plus
  the error list ("structure + error list" instead of "does not load").

## 2. What is shared with the JSON world — and what is deliberately not

- **Shared seam = the node interfaces, not the kind enum.** Lite nodes are plain POJOs; the diff/edit
  integration goes through `de.jare.jsoncasted.diff.DifferableNode` / `sst.SstNode` (jc
  `docs/concepts/sstnode.md`). The jc `diff.NodeKind` enum of the JSON tree is **NOT extended** with
  COMMENT/ERROR — that would drag the JSON parser, writer and wjj edit tree into a Java concern.
  Lite has its own `LiteNodeKind`. The `DifferableNode` adapter is implemented
  (`javaparser.lite.merge.LiteDiffNode`/`LiteDiffTrees`): kinds map to `NodeKind.OBJECT`/`VALUE`, member
  keys are the signature keys, values whitespace-normalized; the precise kind stays in `LiteNodeKind`.
  The `SstNode`/edit-layer adaptation (undo, commands) is still open.
- **Comments are fields, not free-floating nodes.** `leadingComments: List<String>` on the
  declaration node — addressable, editable, diffable, and stable under rename/move (a comment
  travels with its declaration). Free trivia nodes between members would be unstable in the
  keyed/positional edit model. Comments survive parse→print because the model carries them and the
  printer emits them deterministically.
- **Positions/extents live in the lite model only.** Lite nodes carry offsets (`startOffset`,
  `bodyStart`, `bodyEnd` brace extent) needed for ERROR nodes and brace extents. The jc core
  `JsonNode` stays position-less.
- **JSON comment preservation is a separate later phase.** Making the *JSON* parser/writer
  comment-preserving would require positions/trivia in the jc core tree — explicitly out of scope for
  phase 1.

## 3. Model (code-first POJOs + definition → descriptor)

```
LiteCompilationUnit { packageName, imports[], types[], errors[], startOffset, endOffset }
ImportDecl          { name, staticImport, offset }
TypeDecl            { kind: TypeKind, name, modifiers[], annotations[], typeParameters(raw),
                      extendsName, implements[], leadingComments[],
                      methods[], fields[], nestedTypes[], errors[],
                      startOffset, bodyStart, bodyEnd }
MethodDecl          { constructor, modifiers[], annotations[], typeParameters(raw), returnType,
                      name, params[], throws[], leadingComments[],
                      bodyRaw (opaque, without braces), signatureStart, bodyStart, bodyEnd }
FieldDecl           { modifiers[], annotations[], type, name, initializerRaw, leadingComments[],
                      offset }   // enum constants: type == null
ParamDecl           { annotations[], finalModifier, type, name, varargs, offset }
ErrorNode           { offset, message, rawText }
```

Members are **typed lists per kind** (`methods`/`fields`/`nestedTypes`/`errors`), not a polymorphic
member list — simpler meta-model, no interface casting in v1.

Following our code-first pattern (as `de.jare.jsoncasted.gen.GeneratorSetDefinition`):
`LiteParseModelDefinition implements JsonItemDefinition` reflects the POJOs with `@editString`
displays (e.g. a method shows `public int foo(String a)`), `describe()` generates
`javaparser_model.json`. With that descriptor the lite tree is a normal wjj-editable model:
tree view, diff, undo, validation all work unchanged (wjj `docs/concepts/model-editor.md`).
Serialization to JSON uses the standard writer; rewisp's JSON MCP tools (`json_search`, `json_get`,
`json_diff`) operate on the lite model without changes.

## 4. Parser and printer

- `JavaLiteParserService.parse(String source) → LiteCompilationUnit` — never throws on syntax
  errors (recovery into ERROR nodes), throws only on IO. Mirrors the service pattern of
  `de.jare.jsoncasted.io.parserservice` (static parse entry, resource result, debug level) but NOT
  its JSON grammar: the Java grammar is scanned by the lite tokenizer itself.
- Recovery sync points: on an unexpected token at declaration level, an ERROR node captures the raw
  text up to the next plausible sync (`}` at the same depth, or the next modifier/`{`) and parsing
  continues there. Brace stack mismatches become ERROR nodes with the unmatched region.
- `JavaLitePrinter.print(LiteCompilationUnit) → String` — deterministic printing (fixed indent,
  comments above their declaration, `bodyRaw` verbatim inside braces). **Consequence to accept:**
  original formatting is normalized on print; the model is the truth, not the original layout.
  Parse→print→parse→print is idempotent.

## 5. Layer mapping

| REWRITE Lite layer | In the model |
|---|---|
| Layer 1 brace mountains | tokenizer masking + brace stack; failures → `ErrorNode` |
| Layer 2 signatures | `TypeDecl`/`MethodDecl`/`FieldDecl`/`ParamDecl` structure |
| method bodies | `bodyRaw` + brace extent — opaque, printed verbatim, never parsed |
| Layer 3 usages | regex over raw text — outside the model |

## 6. Edit-tool boundary (informational; owned by rewisp)

Declaration-level edits (rename/move/add/remove class, method, field; annotations) are structural on
this model — they are ordinary wjj/jce commands once the descriptor exists. Body-level edits stay
textual on `bodyRaw`. Generator merge is additive on signature positions — consistent with the
MERGE engine implemented (sidecar `.gen/*.base` + lite-parser 3-way,
  wjj `docs/concepts/generator-as-model.md` §6.2–6.3; `gen.engine.MergeEngine` +
  `javaparser.lite.merge.LiteThreeWayMerger`); brace extents provide the text anchors.

## 7. Cross references

- jc `docs/concepts/sstnode.md` — the shared node view this model plugs into.
- jc `docs/concepts/tree-diff.md` — diff/merge requirements over that node view.
- wjj `docs/concepts/model-editor.md` / `model-view.md` — editing any descriptor-backed model.
- rewisp `docs/ANFORDERUNG-rewisp-lite-parse-model.md` — the originating requirement.
- wjj `docs/concepts/generator-as-model.md` §6.2–6.3 — MERGE engine (implemented) consuming brace extents.

## 8. Implementation status (steps 1–9, all on `feature/repo-split-four-levels`, committed as `723b7c1`)

| Step | What | Key classes | Tests |
|---|---|---|---|
| 1 | Model POJOs + meta-model (validates, write→read roundtrip) | `LiteCompilationUnit`, `TypeDecl`, `MethodDecl`, `FieldDecl`, `ParamDecl`, `ImportDecl`, `ErrorNode`, `LiteNodeKind`, `TypeKind`, `LiteParseModelDefinition` | `JavaLiteModelNGTest` (2) |
| 2 | Source parser: Layer-1 tokenizer masking + Layer-2 signatures, ERROR recovery, comments | `JavaLiteTokenizer`, `JavaLiteParserService` | `JavaLiteParserNGTest` (7) |
| 3 | Deterministic printer, verbatim blobs, idempotent print∘parse | `JavaLitePrinter` | `JavaLitePrinterNGTest` (3, incl. real jc file) |
| 4 | Indent-aware brace matching + endless-loop guard | `BraceMatcher` | `JavaLiteBraceRecoveryNGTest` (5) |
| 5 | Whole source tree in memory, indexes, cross-file resolve | `LiteProject`, `JavaLiteProjectService.loadProject` | `JavaLiteProjectNGTest` (3; jc tree: 288 files ~110 ms) |
| 6 | JAR/classpath lane at signature level (no decompiler) | `JavaLiteClassFileReader`, `loadJar`, `loadSourcesAndJars` | `JavaLiteJarNGTest` (3) |
| 7 | Big roundtrip on the built jc+jce jars: class bytes → model → print → reparse → identical signatures | — | `JavaLiteJarRoundtripNGTest` (1; 484 units) |
| 8 | jc + jce source trees load and merge (387 units), cross-resolve | — | `JavaLiteProjectNGTest` |
| 9 | mvn lane: pom.xml (JDK DOM, XXE-hardened, `${}` substitution), sources + dependency jars from `~/.m2`, test tree with test scope | `mvn.MavenPomReader`, `mvn.PomInfo`, `mvn.PomDependency`, `loadMavenProject(pom, includeTestScope)` | `JavaLiteMavenNGTest` (4; jc: 924 units, 0 warnings) |

Bugs found and fixed by the tests along the way: string `ConstantValue` quoting, constructor-name
normalization incl. `$` (anonymous classes), package-info/module-info produce no type, `<clinit>`
skipped by the printer, enum-constant lookahead, safe `raw()` + hard step cap against endless loops.

## 9. Open items

- **Multi-Deklarationen (fixed 2026-12-21):** `int x, y;` parst jetzt als ein `FieldDecl` pro
  Deklarator (Typ/Modifier/Annotationen geteilt, Initializer stoppt an `,`/`;` auf Depth 0) —
  vorher ERROR-Knoten bzw. Initializer fraß `, t`. Tests
  `JavaLiteParserNGTest.multiDeclarationFields*`; Bug-Report rewisp
  `docs/bugs/2026-12-21-lite-parser-multi-field-declarations-become-error-node.md`.
- **Diff adapter (done):** `javaparser.lite.merge.LiteDiffNode`/`LiteDiffTrees` wrap lite
  nodes as `DifferableNode` (OBJECT/VALUE, signature keys as member keys, whitespace-normalized values),
  so `TreeDiffer`/`ThreeWayDiffer` run on lite trees; wjj renders them via `LiteJavaDiff`.
- **Undo/TX adapter (done 2026-12-22, lite-native — no SstNode embedding needed, jc stays free of
  jce):** `LiteUndoHistory` with member snapshots (`LiteCopy` deep copies, `LiteNorm` merge keys),
  `begin/record/commit/rollback/undoLastCommitted`; 3-way diff against a base stays with
  `LiteThreeWayMerger`. Requirement: `docs/requirements/2026-12-22-requirement-sstnode-undo-adapter-lite.md`;
  tests `LiteUndoHistoryNGTest`.
- **Merge consumer (done):** `de.jare.javaparser.lite.merge.LiteThreeWayMerger`/`LiteStructuralDiff`
  implement the generator phase-1 MERGE on lite trees (wjj generator-as-model.md §6.2), used by
  `gen.engine.MergeEngine` — matching by signature key, no `DifferableNode` needed there. The
  `DifferableNode` adapter below is for the wjj diff view over lite trees.
- **Anonymous classes (done 2026-12-22):** a field initializer `new X(args) { ... }` parses into `FieldDecl.anonymousClass` as its own `TypeDecl` (kind ANONYMOUS, extendsName=X, headerParamsRaw=args) with structurally parsed members; array creations `new X[]{...}` stay raw initializers; the printer reconstructs the anonymous class from the structure (idempotent). Method bodies stay opaque. Requirement: `docs/requirements/2026-12-22-requirement-anonymous-class-typedecl.md`; tests `JavaLiteAnonClassNGTest`.
- **Header constructs (fixed 2026-12-22, found by the big roundtrip):** generic implements/extends/throws
  clauses (`readTypeList` now uses `readType`), annotations before nested type keywords (dotted-name-only
  skip in `isTypeStart`), `non-sealed` modifier, compact record constructors (`public R { ... }`).
  After these fixes the whole jc+jce+wjj corpus (src+test, 875 units) parses with ZERO recovery errors.
- **Brace matching (fixed 2026-12-22):** `BraceMatcher` is pure stack nesting now — the old indent-equal search misfired on wrapped header lines (`... ) {` on a deeper continuation line) and produced 200+ phantom recovery errors on wjj sources; only genuinely unmatched/unclosed braces are reported. Enum constants now print comma-separated (`A("x"), B;`) so they reparse. Guard: `JavaLiteBigRoundtripNGTest` (jc+jce+wjj src, 531 src units + 344 test-tree units (round 2): 14+8 recovery errors, all clean units printer-idempotent, anonymous-class fields survive, usage query works, 25 real units pass a 3-way merge smoke (rename survives).)
- **Whitebox review fixes (2026-12-21, after the big roundtrip):** (A1) stray closers (`)`/`]`) no
  longer push depth counters below zero — both `skipToSync` and `readInitializerAtDepthZero` clamp
  with `Math.max(0, ...)`, and a `}` at depth 0 in an initializer is treated as the enclosing body's
  closer (returned unconsumed); before, `int broken = f(1));` made the initializer scanner run to EOF
  and swallow all following members. (A2) the anonymous-class body loop recovers per member
  (try/catch around `parseMember`, error goes to `anon.getErrors()`) instead of discarding the whole
  structured anon class. (A3) `JavaLiteProjectService.loadJar` reads each entry in its own
  try-with-resources and skips unreadable entries (exception, or a unit with errors but no types)
  with a warning instead of aborting the jar. (A4) `loadSourcesAndJars` warns on duplicate class
  entries across jars (last wins). (B5) dead `"non-sealed"` token removed from `MODIFIERS` (handled
  via `isNonSealedAt`). Regression tests: `JavaLiteParserNGTest.strayCloser*`,
  `JavaLiteAnonClassNGTest.anonClassWithOneBrokenMemberKeepsStructure`,
  `JavaLiteJarNGTest.corruptClassEntryIsSkippedWithWarning` / `duplicateClassEntryAcrossJarsWarns`.
  jc suite 457/457.
- **oagg corpus fixes (2026-12-21, external corpus `git_oagg/src`, 383 units):** three constructs of
  old-style Java broke the parser and are now handled. (1) The ',' inside generic constructor args
  (`new HashMap<String, Integer>()`) split multi-declarations — `readInitializerAtDepthZero` now tracks
  angle depth; a '<' counts only when a matching '>' followed by '(' is ahead
  (`looksLikeGenericArgsAhead`), so comparisons (`a < b`) still split. (2) C-style array declarators
  (`int array[]`, `Class<?> paramTypes[]`) normalize to Java-style types (`int[]`, `Class<?>[]`) in
  fields AND params — print emits the normalized form and reparses idempotently. (3) Comments inside a
  field initializer / enum constant body no longer re-attach as leading comments of the next member
  (`skipCommentsBefore` after the field ';'/enum constant) — print→reparse→print is idempotent.
  Corpus guard `JavaLiteOaggCorpusNGTest`: 383/383 units, ZERO recovery errors, all clean units
  printer-idempotent, usage query finds 331 class declarations. Unit tests:
  `JavaLiteParserNGTest.genericConstructorArgsDoNotSplitMultiDeclaration` /
  `cStyleArrayDeclaratorsNormalizeToJavaStyle` / `commentsInsideInitializerDoNotDuplicateOnReparse`.
  jc suite 463/463.
- **supply corpus fixes (2026-12-21, external corpus `git_supply` src+src_earth+src_jme+src_world+test+test_jme,
  346 units):** (1) empty member declarations — a stray ';' after a method body (`void m() { ... };`,
  legal JLS) — are skipped at member level and between top-level types instead of becoming ERROR nodes
  (found in `OrthoCam___bak___.java`). (2) Comments inside enum-constant args (`Z(/* deep */) { ... }`)
  or anonymous-class args (`new Runnable(/* why */) { ... }`) stay in the raw args only
  (`skipCommentsBefore` right after the arg parens) and no longer re-attach as leading comments of the
  first body member — fixes the last non-idempotent unit (`TerrainCalcStepBarsTemplate.java`).
  Corpus guard `JavaLiteSupplyCorpusNGTest`: 346/346 units, ZERO recovery errors, all units
  printer-idempotent, 10 anonymous-class fields, usage query finds 298 class declarations. Unit tests:
  `JavaLiteParserNGTest.emptyMemberDeclarationsAreSkipped` /
  `commentsInsideConstantOrAnonArgsDoNotDuplicateOnReparse`. jc suite 468/468.
- **External corpora → committed mirror fixtures (2026-12-21):** the external source trees
  (git_oagg/src: 383 units, git_supply all src/test roots: 346 units,
  git_java-mcp-server_original/src: 45 units) were probed locally and all parse with ZERO recovery
  errors and full printer idempotence — but they are NOT referenced by any committed test (they do
  not exist on other machines, so the tests would only skip there). Instead, every error pattern
  found in them is committed as a minimal mirror fixture under `test_assets/assets/lite_mirrors/`
  (7 files: C-style array declarators, generic-ctor-comma in multi-declarations, comments inside
  array initializers / enum-constant args / anon-class args, empty member declarations, stray closers)
  and guarded portably by `JavaLiteMirrorCorpusNGTest` — expected error counts per file
  (only ReviewStrayClosers carries 2, by design), structural asserts, and print→reparse→print
  idempotence on all clean mirrors. Runs identically on every machine. jc suite 465/465.
- **Trailing comments (fixed 2026-12-22, rewisp bug N131):** a comment starting on the same line as
  the end of the previous member is a TRAILING comment, not a leading comment of the next member. The
  parser stores it on the previous member as the raw slice incl. the gap
  (`FieldDecl`/`MethodDecl`/`TypeDecl.trailingComment`), and the printer emits it verbatim after the
  member — so it stays byte-exact on its original line even when a member is inserted after it
  (previously it moved to its own line below the inserted member, or was dropped when the member was
  last). Own-line comments before the closing '}' are kept as `TypeDecl.closingComments`, EOF leftovers
  as `LiteCompilationUnit.closingComments`. Regression:
  `JavaLitePrinterNGTest.trailingCommentStaysOnItsLineWhenMemberIsInserted`, mirror fixture
  `TrailingCommentOnMember.java`. jc suite 466/466.
- **Parser refactor (2026-12-22, review): common service methods extracted inside the parser inner
  class — `recoverFrom(f, start, sink)` replaces the 4 identical skipToSync+progress-guard+ErrorNode
  catch blocks (unit loop, outer unit catch, parseMembers, anon body); `consumeCommentsUpTo(offset,
  prevEnd, prevMember, sink)` is the shared comment consumer behind `takeLeadingComments` and the
  closing-comment block before '}'; `isOpenSymbol`/`isCloseSymbol` classify symbols for all
  depth-zero scanners; `balancedAngles()` now delegates to `balanced("<", ">")`. Side fix:
  `readUntilSemicolonAtDepthZero` (annotation default values) now clamps stray closers at depth 0 and
  stops at an enclosing '}' like the initializer scanner — regression test
  `JavaLiteParserNGTest.strayCloserInAnnotationDefaultDoesNotSwallowFollowingMembers`. jc suite 467/467.
- **Annotation types in source (fixed 2026-12-22, found by the refactor review):** '@interface'
  was consumed as an annotation usage, so annotation-type declarations never parsed;
  `readModifiersAndAnnotations` now leaves '@interface' to `parseTypeDecl`. Side fix: the
  `default <value>;` branch of annotation methods expected a second ';' after
  `readUntilSemicolonAtDepthZero` (which already consumes it) — removed. Mirror fixture
  `AnnotationTypeWithDefault.java`.
- **wjj edit integration:** units serialize via `LiteParseModelDefinition`; `LiteProject` itself and the
  POM POJOs are not yet wired into a definition (single-doc serialization of a whole project).
- **JSON comment preservation (phase 2):** COMMENT nodes for JSON documents — needs positions/trivia
  in the jc core tree; deliberately separate from this work.
- **rewisp-side edit-tool selection** (which tools survive the signature cut) — owned by rewisp.
- **mvn v2:** reactor aggregation over `<modules>`, `dependencyManagement` version resolution,
  parent-POM inheritance from the repo.
- **Layer 3 usages (done 2026-12-22):** `LiteUsageQuery.search(LiteProject, Pattern, typeImportFilter)` — regex over raw texts with comments/literals masked via `JavaLiteTokenizer` (offsets preserved), optional import/same-package filter; `UsageHit(file, line, offset, matchedText)`. Fallback only, not typed references. Requirement: `docs/requirements/2026-12-22-requirement-lite-usage-query-fallback.md`; tests `LiteUsageQueryNGTest`.

## 10. Consumer view for rewisp: structure + JSON example

The parse model is a flat signature tree per source file:

```
LiteCompilationUnit            root of one .java file (sourceFile, packageName, offsets)
├── ImportDecl[]               name, staticImport, offset
├── TypeDecl[]                 kind (class/interface/enum/record/@interface), name,
│   │                          modifiers[], annotations[], typeParameters (raw), headerParamsRaw (record),
│   │                          extendsName, implementsNames[], leadingComments[]
│   ├── FieldDecl[]            type, name, initializerRaw (opaque), modifiers, annotations, offset
│   │                          (enum constant: type == null; initializer block: name "<static-init>"/"<init>")
│   ├── MethodDecl[]           constructor, returnType, name, params[], throwsNames[],
│   │                          typeParameters, bodyRaw (opaque, without braces), signatureStart, bodyStart/bodyEnd
│   ├── TypeDecl[]             nested types (recursive)
│   └── ErrorNode[]            recovery: offset, message, rawText
└── ErrorNode[]                unit level (brace-matcher mismatches)
ParamDecl                      annotations, finalModifier, type, name, varargs, offset
```

Rules of thumb for consumers:
- **Bodies are opaque**: `bodyRaw` / `initializerRaw` are verbatim source text (without braces) — edit
  them textually, never parse them. `bodyStart`/`bodyEnd` give the brace extent for anchoring.
- **Errors are data**: `ErrorNode`s sit in the tree where recovery happened; a broken file still yields a
  partial model. Check `errors` on the unit AND on each type.
- **Offsets** are raw source offsets (`signatureStart`, `bodyStart` …) for mapping back to text.
- **Comments** are `leadingComments` on the declaration they precede.

A unit serializes to plain JSON via `LiteParseModelDefinition` (our standard writer, `_class` tags,
`_woodObjectId`s — wjj-editable and diffable like any other model). Example — parsing

```java
package demo;

// greets
public class Greeter {
    private String name = "x";
    public String greet(String who) {
        return "hi " + who;
    }
}
```

yields (trimmed):

```json
{
  "_class": "de.jare.javaparser.lite.LiteCompilationUnit",
  "_woodObjectId": 1,
  "packageName": "demo",
  "imports": [],
  "types": [{
    "_class": "de.jare.javaparser.lite.TypeDecl",
    "kind": "class",
    "name": "Greeter",
    "modifiers": ["public"],
    "leadingComments": ["// greets"],
    "methods": [{
      "_class": "de.jare.javaparser.lite.MethodDecl",
      "constructor": false,
      "modifiers": ["public"],
      "returnType": "String",
      "name": "greet",
      "params": [{ "_class": "de.jare.javaparser.lite.ParamDecl", "type": "String", "name": "who", "offset": 103 }],
      "bodyRaw": "\n        return \"hi \" + who;\n    ",
      "signatureStart": 83, "bodyStart": 115, "bodyEnd": 150
    }],
    "fields": [{
      "_class": "de.jare.javaparser.lite.FieldDecl",
      "modifiers": ["private"], "type": "String", "name": "name",
      "initializerRaw": "\"x\"", "offset": 52
    }]
  }],
  "errors": []
}
```

Project-level lanes (what the server holds): `JavaLiteProjectService.loadProject(srcRoot)` for a source
tree, `loadJar(jar)` for classpath jars (signature level straight from the constant pool — FQN types, no
bodies), `loadMavenProject(pom, includeTestScope)` for the full Maven view (pom info + sources +
`~/.m2` dependency jars + test tree). All merge into one indexed `LiteProject` (`byFile`/`byPackage`/
`byFqn`/`bySimpleName`, `resolveType(name, fromUnit)`).

## References (research, 2025–2026) — fault-tolerant / incremental parsing

- tree-sitter — incremental, error-tolerant; always produces a tree (ERROR/missing nodes): https://github.com/tree-sitter/tree-sitter and https://tree-sitter.github.io/tree-sitter/
- Roslyn red-green tree design — immutable green subtrees shared across reparses, error nodes in the red tree: https://ori-lang.com/docs/compiler-design/04-parser/incremental-parsing/
- Gafter, Toy Incremental Parser — incremental recursive descent preserving all source: https://github.com/gafter/Toy-Incremental-Parser
