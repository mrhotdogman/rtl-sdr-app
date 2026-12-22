#!/usr/bin/env bash
# Uppdaterar repot med senaste rakel-monitor*.zip och committar + pushar.
#
# Användning (i Codespaces-terminalen, i repots rot):
#   1. Dra den nya zip-filen in i filutforskaren (lämna den i repots rot).
#   2. Kör:  ./update.sh            eller   ./update.sh "Eget commit-meddelande"
#
# Skriptet packar upp den nyaste zip-filen, synkar in filerna (borttagna filer
# tas bort), tar bort zip-filen, committar och pushar. Är inget ändrat görs ingen commit.

main() {
  set -euo pipefail

  git rev-parse --is-inside-work-tree >/dev/null 2>&1 || { echo "Kör skriptet inne i git-repot." >&2; return 1; }
  cd "$(git rev-parse --show-toplevel)"

  # Nyaste zip i repots rot (hanterar även "rakel-monitor (1).zip" från webbläsaren)
  local zip
  zip=$(ls -t rakel-monitor*.zip 2>/dev/null | head -n 1 || true)
  if [ -z "${zip}" ]; then
    echo "Hittade ingen rakel-monitor*.zip i $(pwd). Dra in zip-filen först." >&2
    return 1
  fi
  echo "Använder: ${zip}"

  local tmp src
  tmp=$(mktemp -d)
  trap 'rm -rf "$tmp"' RETURN
  unzip -q "$zip" -d "$tmp"

  # Zip-filen innehåller mappen rakel-monitor/; annars används innehållet direkt.
  if [ -d "$tmp/rakel-monitor" ]; then src="$tmp/rakel-monitor"; else src="$tmp"; fi

  # Ta bort spårade filer som inte finns i den nya versionen (rsync behövs inte).
  git ls-files -z | while IFS= read -r -d '' f; do
    if [ "$f" != "update.sh" ] && [ ! -e "$src/$f" ]; then rm -f -- "$f"; fi
  done
  cp -a "$src"/. ./
  # Uppdatera skriptet självt sist (bash har redan läst in hela funktionen).
  [ -f "$src/update.sh" ] && cp -f "$src/update.sh" ./update.sh && chmod +x ./update.sh

  rm -f -- "$zip"

  git add -A
  if git diff --cached --quiet; then
    echo "Inga ändringar att committa – repot är redan uppdaterat."
    return 0
  fi

  local msg="${1:-Uppdatera RAKEL Monitor ($(date +%Y-%m-%d\ %H:%M))}"
  git commit -q -m "$msg"
  git push
  echo
  echo "Klart: committat och pushat. Följ bygget under fliken Actions på GitHub."
}

main "$@"
exit $?
