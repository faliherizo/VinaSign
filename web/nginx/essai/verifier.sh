#!/usr/bin/env bash
# Essai du frontal nginx (VS-055, VS-050) dans l'image réelle : seule une session intégrée est intégrable, par les
# origines que le serveur donne pour son jeton ; le jeton part en en-tête, jamais dans l'URL relayée ; le module
# PDF.js est servi en JavaScript ; les styles n'admettent qu'un nonce neuf à chaque page (VS-141). Prérequis : Docker, python3, curl.
set -euo pipefail
ICI="$(cd "$(dirname "$0")" && pwd)"
PORT_AMONT="${ESSAI_PORT_AMONT:-28777}"
PORT_FRONTAL="${ESSAI_PORT_FRONTAL:-28778}"
TRAVAIL="$(mktemp -d)"
mkdir -p "$TRAVAIL/html" && echo '<html><app-root ngCspNonce="__CSP_NONCE__"></app-root></html>' > "$TRAVAIL/html/index.html" && echo '' > "$TRAVAIL/html/pdf.worker.min.mjs"
python3 "$ICI/amont.py" "$PORT_AMONT" & AMONT=$!
FRONTAL=$(docker run -d -p "$PORT_FRONTAL:8080" -e "VINASIGN_API_URL=http://host.docker.internal:$PORT_AMONT" \
  -e "VINASIGN_ANCETRES_AUTORISES='none'" -e "VINASIGN_FOURNISSEUR_IDENTITE=https://idp.exemple.ca" --add-host host.docker.internal:host-gateway \
  -v "$ICI/../default.conf.template:/etc/nginx/templates/default.conf.template:ro" -v "$TRAVAIL/html:/usr/share/nginx/html:ro" \
  nginxinc/nginx-unprivileged:1.27-alpine)
trap 'docker rm -f "$FRONTAL" >/dev/null; kill "$AMONT"; wait "$AMONT" 2>/dev/null; rm -rf "$TRAVAIL"' EXIT
for _ in $(seq 1 30); do curl -sf -o /dev/null "localhost:$PORT_FRONTAL/" && break; sleep 1; done

echecs=0
attendre() { # chemin, motif attendu dans les en-têtes
  if curl -s -D - -o /dev/null "localhost:$PORT_FRONTAL$1" | grep -qiE "$2"; then echo "ok    $1 : $2"; else echo "ÉCHEC $1 : $2"; echecs=$((echecs + 1)); fi
}
attendre /integre/JETON_VALIDE_0123456789 "frame-ancestors https://rh\.exemple\.ca\"?\s*$"
attendre /integre/JETON_VALIDE_0123456789 "^cache-control: no-store"
attendre /integre/AUTRE_JETON_0123456789 "frame-ancestors 'none'"
attendre /s/JETON_VALIDE_0123456789 "frame-ancestors 'none'"
attendre / "frame-ancestors 'none'"
attendre / "connect-src 'self' https://idp\.exemple\.ca; frame-src 'self' https://idp\.exemple\.ca;"
attendre /pdf.worker.min.mjs "^content-type: text/javascript"
attendre / "^cache-control: no-store"
attendre /enveloppes/une-route "^cache-control: no-store"

# VS-141 : nonce de l'en-tête = nonce de la page, neuf à chaque réponse, jamais « unsafe-inline » ; même chose sur le
# repli des routes de l'application et sur la page d'une session intégrée.
nonce() { # chemin → « nonce de l'en-tête|nonce de la page »
  local entetes corps
  entetes=$(curl -s -D - -o "$TRAVAIL/corps" "localhost:$PORT_FRONTAL$1")
  corps=$(cat "$TRAVAIL/corps")
  echo "$(echo "$entetes" | grep -io "style-src 'self' 'nonce-[0-9a-f]*'" | sed -E "s/.*nonce-([0-9a-f]*)'/\1/")|$(echo "$corps" | sed -nE 's/.*ngCspNonce="([^"]*)".*/\1/p')"
}
for chemin in / /enveloppes/une-route /integre/JETON_VALIDE_0123456789; do
  premier=$(nonce "$chemin"); second=$(nonce "$chemin")
  if [[ "$premier" =~ ^([0-9a-f]{32})\|([0-9a-f]{32})$ ]] && [ "${BASH_REMATCH[1]}" = "${BASH_REMATCH[2]}" ] && [ "$premier" != "$second" ]; then
    echo "ok    $chemin : nonce de 128 bits, le même dans l'en-tête et la page, neuf à chaque réponse"
  else
    echo "ÉCHEC $chemin : nonce « $premier » puis « $second »"; echecs=$((echecs + 1))
  fi
done
if curl -s -D - -o /dev/null "localhost:$PORT_FRONTAL/" | grep -qi "unsafe-inline"; then echo "ÉCHEC / : unsafe-inline"; echecs=$((echecs + 1)); else echo "ok    / : aucun unsafe-inline"; fi

[ "$echecs" -eq 0 ] && echo "Frontal conforme." || { echo "$echecs écart(s)."; exit 1; }
