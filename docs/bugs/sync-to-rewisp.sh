#!/usr/bin/env bash
# sync-to-rewisp.sh — spielt die Bug-Handover-Dateien aus jc/docs/bugs/ zurueck in das
# rewisp-Repo ("zurueckspielen" statt manuellem Kopieren):
#   1. kopiert docs/bugs/2*.md nach <rewisp>/docs/bugs/
#   2. registriert jede noch nicht referenzierte Datei als neue N-Zeile in <rewisp>/docs/BUGS.md
#      (Frontmatter Datum/Schwere wird geparst; Dateien mit Status "gefixt"/"fixed" werden nur
#      kopiert, nicht als offen registriert — BUGS.md fuehrt nur offene Punkte).
#
# Aufruf (aus jc-Repo oder ueber Pfad):
#   docs/bugs/sync-to-rewisp.sh [pfad-zum-rewisp-repo]
# Default: ../git_java-rewisp-mcp-server (Sibling von jc), overridable via REWISP_REPO.
#
# Duplikat-Erkennung: eine Datei wird NICHT neu registriert, wenn BUGS.md ihren Dateinamen schon
# referenziert ODER die Datei selbst "BUGS.md als N.." nennt (bereits getrackt).
set -euo pipefail

JC_BUGS="$(cd "$(dirname "$0")" && pwd)"
REWISP="${1:-${REWISP_REPO:-$(cd "$JC_BUGS/../.." && pwd)/../git_java-rewisp-mcp-server}}"
REWISP_BUGS="$REWISP/docs/bugs"
BUGS_MD="$REWISP/docs/BUGS.md"

if [ ! -d "$REWISP_BUGS" ] || [ ! -f "$BUGS_MD" ]; then
    echo "FEHLER: $REWISP sieht nicht nach dem rewisp-Repo aus (docs/bugs oder docs/BUGS.md fehlt)." >&2
    echo "Usage: $0 [pfad-zum-rewisp-repo]" >&2
    exit 1
fi

mkdir -p "$REWISP_BUGS"

copied=0
registered=0
skipped=0

for f in "$JC_BUGS"/2*.md; do
    [ -e "$f" ] || continue
    base="$(basename "$f")"
    dest="$REWISP_BUGS/$base"
    if ! cmp -s "$f" "$dest" 2>/dev/null; then
        cp "$f" "$dest"
        copied=$((copied + 1))
        echo "kopiert: $base"
    fi

    # bereits in BUGS.md referenziert (Dateiname oder "BUGS.md als N.." in der Datei, auch mit Backticks)?
    if grep -q "bugs/$base" "$BUGS_MD" || grep -qE 'BUGS\.md`?\s+als N' "$f"; then
        skipped=$((skipped + 1))
        echo "uebersprungen (bereits getrackt): $base"
        continue
    fi
    # gefixt -> nur Ablage, kein offener Eintrag
    if grep -qiE '^\- \*\*Status:\*\* (gefixt|fixed)' "$f"; then
        skipped=$((skipped + 1))
        echo "uebersprungen (gefixt, nur Ablage): $base"
        continue
    fi

    title="$(sed -n 's/^# \(Bug\|Unannehmlichkeit\): /\1: /p' "$f" | head -1 | tr '|' '\\|')"
    [ -n "$title" ] || title="$(head -1 "$f" | tr '|' '\\|')"
    sev="$(sed -n 's/^- \*\*Schwere:\*\* //p' "$f" | head -1)"
    [ -n "$sev" ] || sev="—"

    next=$(( $(grep -oE 'N[0-9]+' "$BUGS_MD" | tr -d 'N' | sort -n | tail -1) + 1 ))
    row="| N$next | $title (Schwere: $sev) | bugs/$base | — |"

    # eigene Sektion ans Ende von BUGS.md
    if ! grep -q '^## Open from bug handover' "$BUGS_MD"; then
        printf '\n---\n\n## Open from bug handover (jc docs/bugs -> docs/bugs, via sync-to-rewisp.sh)\n\n| No. | Finding | Reference | Plan |\n|-----|---------|-----------|------|\n' >> "$BUGS_MD"
    fi
    printf '%s\n' "$row" >> "$BUGS_MD"
    registered=$((registered + 1))
    echo "registriert: N$next <- $base"
done

echo "---"
echo "kopiert: $copied, registriert: $registered, uebersprungen: $skipped"
echo "Rewisp-Repo: $REWISP (uncommitted — commit dort manuell oder per eigenem Flow)"
