# Bug-Meldungen für jc (Uebergabe aus rewisp)

Kopie aus `D:\git_java-rewisp-mcp-server\docs\bugs\` (Branch `feature/rewisp-lite`, Stand 2026-12-21).
Nur ruebergekopiert — rewisp committet nicht in dieses Repo.

**Scope:** Nur Meldungen, die den jc-Lite-Parser / jc-Code betreffen, liegen hier.
Die rewisp-seitigen Tool-Meldungen (edit_line, remove_member, add_field, ...) wurden auf
Wunsch wieder entfernt — die bleiben in rewisp `docs/bugs/` + `docs/BUGS.md`.

Verbleibend:

- `2026-12-21-lite-parser-multi-field-declarations-become-error-node.md` — **bereits gefixt in jc**
  (`a4e77c9`, jc-Suite 435/435) — nur zur Ablage.

Reine jc-relevante Nachbestellungen stehen in rewisp `docs/JC-NACHBESTELLUNGEN.md`
(SstNode/undo adapter, Layer-3 usages as query service, anonymous classes as own TypeDecl).

## Requirements (new 2026-12-22)

Pure jc requirements now live in `docs/requirements/` (no longer as bug reports here):
- `2026-12-22-requirement-lite-usage-query-fallback.md` — Layer-3 usage query (regex over masked raw texts + optional import filter)
- `2026-12-22-requirement-anonymous-class-typedecl.md` — anonymous classes as their own TypeDecl
- `2026-12-22-requirement-sstnode-undo-adapter-lite.md` — SstNode/undo adapter for lite trees
