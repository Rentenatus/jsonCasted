# Bug-Meldungen aus rewisp (Uebergabe)

Kopie aus `D:\git_java-rewisp-mcp-server\docs\bugs\` (Branch `feature/rewisp-lite`, Stand 2026-12-21).
Nur ruebergekopiert — rewisp committet nicht in dieses Repo. Triage/Statuspflege liegt beim jc-Team.

Hinweise zur Einordnung:

- Die meisten Meldungen betreffen **rewisp-seitige** Tools (edit_line, remove_member, add_field, ...),
  nicht den jc-Lite-Parser — bitte entsprechend routen.
- `2026-12-21-lite-parser-multi-field-declarations-become-error-node.md` ist **bereits gefixt in jc**
  (jc-Suite 435/435) — nur zur Ablage.
- Reine jc-relevante Nachbestellungen stehen in rewisp `docs/JC-NACHBESTELLUNGEN.md`
  (SstNode/Undo-Adapter, Layer-3-Usages als Query-Service, anonyme Klassen als eigene TypeDecl).

## Automatisches Zurueckspielen nach rewisp

`sync-to-rewisp.sh` (in diesem Ordner) spielt alle Bug-Dateien (`2*.md`) automatisch zurueck in das
rewisp-Repo (`../git_java-rewisp-mcp-server`, overridable via Argument oder `REWISP_REPO`):

1. kopiert neue/geaenderte Dateien nach `rewisp/docs/bugs/`,
2. registriert noch nicht referenzierte Dateien als neue N-Zeile in `rewisp/docs/BUGS.md`
   (neue Sektion „Open from bug handover", Nummer = max N + 1; Frontmatter Datum/Schwere wird geparst).

Duplikat-Schutz: Dateien, die BUGS.md schon referenziert (Dateiname) oder die selbst
"BUGS.md als N.." nennen, werden nicht doppelt registriert; Dateien mit Status „gefixt" werden
nur kopiert (BUGS.md fuehrt nur offene Punkte). Der Lauf ist idempotent.

Aufruf: `docs/bugs/sync-to-rewisp.sh [rewisp-repo-pfad]` — Commits im rewisp-Repo bleiben beim
rewisp-Team (Script meldet das Ergebnis uncommitted).
