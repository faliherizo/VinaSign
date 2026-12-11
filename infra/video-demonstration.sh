#!/usr/bin/env bash
# Vidéo de la vitrine, de A à Z et à vitesse réelle : tournée par le test de bout en bout bdd/demo/demonstration.spec.ts,
# contre la plateforme démarrée par infra/demarrer-plateforme.sh --avec-confiance (la console montre les vrais services). Le test crée ses utilisateurs en base : il lit les identifiants du .env, jamais affichés.
#
#   ./infra/video-demonstration.sh            voix, tournage, montage (médias dans bdd/medias/demo)
#   ./infra/video-demonstration.sh publier    idem, puis envoi vers le serveur de démonstration
set -euo pipefail
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a
curl -sf "http://localhost:${VINASIGN_PORT}/actuator/health" > /dev/null \
  || { echo "❌ serveur absent : lancer d'abord ./infra/demarrer-plateforme.sh --avec-confiance"; exit 1; }
[ -f confiance/target/confiance.pid ] && kill -0 "$(cat confiance/target/confiance.pid)" 2> /dev/null \
  || { echo "❌ services de confiance absents : lancer ./infra/demarrer-plateforme.sh --avec-confiance"; exit 1; }
cd bdd
node outils/video.mjs voix
node outils/video.mjs tourner
node outils/video.mjs monter
[ "${1:-}" = publier ] && node outils/video.mjs publier
echo "✓ vidéo prête : bdd/medias/demo"
