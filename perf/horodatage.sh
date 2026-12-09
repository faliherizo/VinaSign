#!/usr/bin/env bash
#
# VS-164 — porte de performance de la TSA : 50 requêtes/s pendant 2 minutes, P95 ≤ 300 ms, P99 ≤ 600 ms, erreurs < 0,1 %.
# Prépare une demande RFC 3161 avec openssl (empreinte SHA-256 d'un contenu aléatoire, certificat demandé), puis délègue
# l'exécution et la validation des SLO à run.sh. Cible : connecteur public du service confiance (BASE_HOST, BASE_PORT).
#
set -euo pipefail
cd "$(dirname "$0")"

DONNEES="$(mktemp -d)"
trap 'rm -rf "$DONNEES"' EXIT
head -c 1024 /dev/urandom > "$DONNEES/contenu"
openssl ts -query -data "$DONNEES/contenu" -sha256 -cert -no_nonce -out "$DONNEES/demande.tsq"

PLAN=confiance-horodatage.jmx \
BASE_PORT="${BASE_PORT:-${VINASIGN_CONFIANCE_PORT_PUBLIC:-8080}}" \
THREADS="${THREADS:-20}" RAMPUP="${RAMPUP:-10}" \
SLO_WRITE_P95="${SLO_WRITE_P95:-300}" SLO_WRITE_P99="${SLO_WRITE_P99:-600}" \
JMETER_ARGS="-Jdemande=$DONNEES/demande.tsq -Jdebit=${DEBIT:-50} -Jduree=${DUREE:-120}" \
  ./run.sh
