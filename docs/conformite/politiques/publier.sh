#!/usr/bin/env bash
# Publication des politiques (VS-200) : chaque politique Markdown de ce dossier devient « <code>.pdf » dans le dossier de
# sortie, prêt à être servi par le service de confiance (vinasign.confiance.publication.politiques.<code>, VS-175).
# Le code de publication est le nom du fichier ; la version et la date sont lues dans le bloc de métadonnées du document.
# Un manifeste « politiques.sha256 » donne l'empreinte, la version et la date de chaque PDF, à consigner au journal lors
# du dépôt. Déposé à côté des PDF, il sert au service de confiance à publier l'inventaire (GET /politiques) ; le service
# refuse de démarrer si une empreinte du manifeste ne correspond plus au PDF.
#
# Usage : ./publier.sh <dossier de sortie>      Prérequis : pandoc, Chrome ou Chromium (CHROME_BIN).
set -euo pipefail

ici="$(cd "$(dirname "$0")" && pwd)"
sortie="${1:?dossier de sortie requis}"
chrome="${CHROME_BIN:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
mkdir -p "$sortie"
sortie="$(cd "$sortie" && pwd)"
travail="$(mktemp -d)"
trap 'rm -rf "$travail"' EXIT

: > "$sortie/politiques.sha256"
for source in "$ici"/*.md; do
  code="$(basename "$source" .md)"
  [ "$code" = "README" ] && continue
  version="$(grep -m1 -E '^\| *Version *\|' "$source" | awk -F'|' '{gsub(/ /,"",$3); print $3}')"
  if [ -z "$version" ]; then
    echo "Version absente du bloc de métadonnées : $source" >&2
    exit 1
  fi
  date_document="$(grep -m1 -E '^\| *Date *\|' "$source" | awk -F'|' '{gsub(/ /,"",$3); print $3}')"
  if ! [[ "$date_document" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
    echo "Date (AAAA-MM-JJ) absente du bloc de métadonnées : $source" >&2
    exit 1
  fi
  pandoc "$source" --standalone --metadata title="$code $version" --css "$ici/politique.css" --embed-resources \
    -o "$travail/$code.html"
  "$chrome" --headless=new --disable-gpu --no-pdf-header-footer --print-to-pdf="$sortie/$code.pdf" \
    "file://$travail/$code.html" 2>/dev/null
  if [ "$(head -c 5 "$sortie/$code.pdf")" != "%PDF-" ]; then
    echo "PDF invalide : $code" >&2
    exit 1
  fi
  (cd "$sortie" && shasum -a 256 "$code.pdf") | sed "s/\$/  version $version  date $date_document/" >> "$sortie/politiques.sha256"
  echo "$code $version"
done
