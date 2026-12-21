# Concept: Quasi-Kernel Stabilization ↔ Deterministic Pipeline

**Status:** idea / analysis stage — a self-contained write-up of the graph-theoretic idea "replace
stochastic sampling by deterministic stabilization on a quasi-kernel" and its (redundant, by design)
counterparts in our own pipeline. No external paper reference — the concepts below stand on their own
and are already embodied in jc/wjj code.

## 1. The graph-theoretic idea

On a directed graph, a **kernel** is an independent, absorbing vertex set; a **quasi-kernel** relaxes
absorbency to reachability over edge chains of length ≤ 2. Iterating "take a quasi-kernel of the
induced neighborhood, convolve/aggregate over it" produces a sequence of quasi-kernels
`C0, C1, …` that **stabilizes** (`E_Cn = E_Cn+1`) after finitely many steps; if the stable kernel is
not a singleton, a fresh anchor node is attached to all its vertices and the process repeats until all
structure is concentrated in one canonical node. The point: a **deterministic, structurally anchored
embedding** of a graph — as an alternative to stochastic neighborhood sampling (GraphSAGE-style), with
consistency, interpretability and topology preservation instead of run-to-run variance.

## 2. Redundant counterparts in our pipeline (intentional)

| Graph-theoretic concept | Our counterpart | Where |
|---|---|---|
| quasi-kernel as anchor set ("small independent set covering the rest") | `_woodObjectId` roots / sidecar base of a merge / repo roots of a model | `wood-id-notation.md`; `MergeEngine` sidecar `.gen/<file>.base` |
| multi-stage convolution until `E_Cn = E_Cn+1` | idempotent parse→print→parse→print; merge until base == ours (sidecar update converges) | `JavaLitePrinter` (jc lite parser); `MergeEngine` |
| deterministic stabilization instead of sampling | WHOLESALE deterministic regeneration; LLM only in DOC kind (`allowLlm` guard); deterministic phase-1 merge | wjj `generator-as-model.md` §6; jc `GeneratorEngine`, `MergeEngine` |
| canonical single-node embedding | canonical serialized JSON (loss-free round trip); Merkle hash as canonical fingerprint of a tree | `MerkleHasher`; jc writer |
| graph convolution as aggregation over relational proximity | our generator loops (scope REPO/TYPE, ForEach) aggregate model structure into artifacts; calculators aggregate values | jc `gen.engine.GeneratorEngine` |

The redundancy is deliberate: the same principle (deterministic fixed point over a structural anchor,
never stochastic sampling for anything that must be reproducible) is implemented independently at
each layer, so each layer stays correct without the others.

## 3. What this concept adds (beyond the code)

- **Formal vocabulary** for what we already do: "stabilization", "fixed point", "canonical anchor" —
  useful when discussing the merge engine, the printer idempotency, and the generator determinism with
  reviewers.
- **A convergence criterion we can assert in tests**: merge converges when base == ours; printer when
  print(parse(print(x))) == print(x); generator when two runs produce identical Merkle hashes.
- **A candidate canonical representation** for the KG projection (wjj `kg-projection.md`): the
  quasi-kernel of a projected wjj tree as its compact anchor set — a deterministic "summary nodes"
  notion for large models (e.g. a Rechenkern model: the quasi-kernel of the type-dependency graph).
- **A bridge to rule learning**: wjj diffs are graph pairs; learning transformation rules from such
  pairs (neuro-symbolic rule mining, e.g. AnyBURL-style bottom clauses) and verifying them with
  critical-pair analysis (AGG-style) would slot in as a *heuristic candidate generator* — never as
  sole truth (consistent with the DOC-guard: NN proposals, symbolic verification decides).

## 4. Risks / non-goals

- Non-goal: re-implementing the pipeline around quasi-kernels — the existing mechanisms already
  embody the principle; this concept documents and names it.
- Quasi-kernel computation itself (finding one) is nontrivial on large graphs; we do not need it in
  phase 1 — we use the anchors we already have (wood ids, sidecar bases).
- Rule learning from diffs stays heuristic + symbolically verified; no LLM output enters code or
  merge decisions unverified.

## 5. Cross-references

- wjj `docs/concepts/kg-projection.md` (projection the quasi-kernel would summarize)
- wjj `docs/concepts/generator-as-model.md` §6 (OVERWRITE/MERGE determinism)
- jc `docs/concepts/tree-diff.md` (Merkle/fixed-point diff), `validation.md`, `lite-parse-model.md`
- harnes `docs/concepts/harness-kg-memory.md` (learned rules must be verified before promotion)

## 6. Open questions

- Assert convergence criteria as tests (printer idempotency already tested; merge base==ours; generator hash equality)?
- Quasi-kernel computation over the KG projection for very large models — needed at all, or are wood-id anchors enough?

## 7. References (research, 2024–2026)

Graph grammars / graph transformation (rule verification, critical pairs):
- AGG: "AGG: A Graph Transformation Environment for Modeling and Validation of Software" (LNCS 3062) — https://www.user.tu-berlin.de/lieske/tfs/publikationen/Papers04/Tae04.pdf
- AGG documentation — https://www.user.tu-berlin.de/o.runge/AGG/WWW/agg-docu.html
- "The AGG Approach: Language and Environment", Handbook of Graph Grammars, DOI 10.1142/9789812815149_0014
- "Model Transformation by Graph Transformation: A Comparative Study" — https://www.user.tu-berlin.de/lieske/tfs/publikationen/Papers05/TEG+05.pdf
- EPTCS 440 "Graph Computation Models" (2026, incl. LLM-driven GTS synthesis) — https://arxiv.org/abs/2601.03249

Rule learning / neuro-symbolic over KGs (heuristic candidate generation for rules from diffs):
- "Neurosymbolic Methods for Rule Mining" (Ławrynowicz, 2024) — https://arxiv.org/abs/2408.05773
- "Rule Learning over Knowledge Graphs: A Review" — https://d-nb.info/1367508878/34
- OASIcs RW 2024/2025 "Rule-Based Knowledge Graph Completion" (AnyBURL) — https://drops.dagstuhl.de/storage/01oasics/oasics-vol138-rw2024+rw2025/html/OASIcs.RW.2024-2025.1/OASIcs.RW.2024-2025.1.html
- TUNSR, "Towards Unified Neurosymbolic Reasoning on Knowledge Graphs" — https://arxiv.org/abs/2507.03697
- "Neural-Symbolic Methods for Knowledge Graph Reasoning: A Survey" (ACM TKDD) — https://dl.acm.org/doi/10.1145/3686806

GraphSAGE (the sampling baseline this concept replaces with deterministic stabilization):
- Hamilton et al., "Inductive Representation Learning on Large Graphs" — https://arxiv.org/abs/1706.02216
