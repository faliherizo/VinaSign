#!/usr/bin/env bash
# Construit et exécute le spike VS-150. Résultats dans ./resultats/ (certificats d'essai, mesures, journaux).
set -euo pipefail
cd "$(dirname "$0")"
docker build -t vinasign-spike-icp:vs-150 .
rm -rf resultats && mkdir -p resultats && chmod 777 resultats
docker run --rm --add-host confiance.vinasign.test:127.0.0.1 --cpus "${CPUS:-2}" --memory 1g -v "$PWD/resultats:/sortie" \
  -e CHARGE_REQUETES="${CHARGE_REQUETES:-5000}" -e CHARGE_CONCURRENCE="${CHARGE_CONCURRENCE:-32}" \
  vinasign-spike-icp:vs-150
