# Requirement: anonymous classes as their own `TypeDecl` in the lite model

- **Date:** 2026-12-22
- **Status:** open (newly requested by rewisp)
- **Priority:** medium
- **Source:** rewisp `docs/JC-NACHBESTELLUNGEN.md` item 4

## Current behavior
`new X() { ... }` lands as an opaque initializer blob in the field/method signature tree.
Structural edits inside anonymous classes are therefore impossible; rewisp has to touch raw
text (`LiteTransformRunner.replaceInAnonymousBlocks`).

## Expected behavior
An anonymous class is represented as its own `TypeDecl` (kind=ANONYMOUS, supertype=X) in the
lite tree, with its own members (MethodDecl/FieldDecl). The printer stays byte-compatible.
This makes signature edits inside anonymous classes structured and lets the raw-text fallback
in rewisp be dropped.
