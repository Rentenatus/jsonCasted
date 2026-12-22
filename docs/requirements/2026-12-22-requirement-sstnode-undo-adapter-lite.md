# Requirement: SstNode/undo adapter for lite trees (TX undo on lite edits)

- **Date:** 2026-12-22
- **Status:** done in jc 2026-12-22 (`LiteUndoHistory` + `LiteCopy`, lite-native undo with member snapshots; tests `LiteUndoHistoryNGTest`)
- **Priority:** medium
- **Source:** rewisp `docs/JC-NACHBESTELLUNGEN.md` item 2; jce concept §9 (SstNode/undo)

## Context
rewisp runs transactions (begin/commit/rollback) over the lite edit layer. Undo on lite edits
(granular rollback_transaction, diff against base) lacks an undo-capable tree adapter analogous
to jce/SstNode.

## Expected behavior
An adapter embedding `LiteCompilationUnit` trees into SstNode structures (or a lite-native undo
history with snapshots of the affected members), so rewisp can run TX undo and 3-way diffs
against a base on the lite level without a raw-text fallback.
