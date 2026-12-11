#!/usr/bin/env bash
# Démarrage de la plateforme comme l'étape 3 de ci.sh, pour tourner la vidéo de démonstration.
# Ne montre aucune valeur du .env ; laisse le serveur tourner en arrière-plan (PID dans serveur/target/serveur.pid).
# Arrêt : kill "$(cat serveur/target/serveur.pid)".
#
#   ./infra/demarrer-plateforme.sh                  plateforme seule (la console de la confiance dit qu'aucun service n'est relié)
#   ./infra/demarrer-plateforme.sh --avec-confiance démarre aussi les services de confiance du poste (infra/demarrer-confiance.sh)
#                                                   et y relie le serveur : console, page /confiance, demandes de cachet
set -euo pipefail
cd "$(dirname "$0")/.."
RACINE=$PWD; JAVA21=$(/usr/libexec/java_home -v 21)
set -a; . ./.env; set +a
docker compose --env-file .env -f infra/docker-compose.dev.yml up -d --wait \
  || echo "⚠ base de développement : --wait a échoué, on continue si les conteneurs tournent"
docker compose -f infra/bacs-a-sable/docker-compose.yml up -d --wait oidc icp pyhanko conversion \
  || echo "⚠ bacs à sable : --wait a échoué, on continue si les conteneurs tournent"
OIDC="http://localhost:${VS_OIDC_PORT:-28094}/portail"
if [ "${1:-}" = --avec-confiance ]; then
  ./infra/demarrer-confiance.sh
  ETAT_CONFIANCE="$RACINE/infra/confiance-locale/etat"
  set -a; . "$ETAT_CONFIANCE/plateforme.env"; set +a
  export VINASIGN_CACHETS_PIN="$(cat "$ETAT_CONFIANCE/pin")" VINASIGN_CACHETS_CHAINE_AUTORITE="$(cat "$ETAT_CONFIANCE/ac-signatures.pem")"
fi
# La console (origine propre) écrit au serveur par le relais de ng serve : son origine est admise (CORS), services de
# confiance démarrés ou non — sans eux, elle dit qu'aucun n'est raccordé.
CONSOLE_ORIGINE="http://localhost:${VINASIGN_CONSOLE_PORT:-4302}"
case ",${VINASIGN_ORIGINES_AUTORISEES:-}," in *",$CONSOLE_ORIGINE,"*) ;;
  *) export VINASIGN_ORIGINES_AUTORISEES="${VINASIGN_ORIGINES_AUTORISEES:+$VINASIGN_ORIGINES_AUTORISEES,}$CONSOLE_ORIGINE" ;; esac
echo "… construction du serveur"
(cd serveur && JAVA_HOME="$JAVA21" mvn -q -DskipTests package)
VINASIGN_CLE_CODES="${VINASIGN_CLE_CODES:-$(openssl rand -base64 32)}" VINASIGN_CLE_CHIFFREMENT="${VINASIGN_CLE_CHIFFREMENT:-$(openssl rand -base64 32)}" \
VINASIGN_SMS_FOURNISSEUR="${VINASIGN_SMS_FOURNISSEUR:-simulateur}" VINASIGN_INSCRIPTION_MODE="${VINASIGN_INSCRIPTION_MODE:-bac-a-sable}" \
VINASIGN_DEBIT_ANONYME="${VINASIGN_DEBIT_ANONYME_CAMPAGNE:-1000000}" \
VINASIGN_PORTAIL_EMETTEUR="$OIDC" VINASIGN_PORTAIL_JWKS="$OIDC/jwks" VINASIGN_PORTAIL_AUDIENCE="api://vinasign-bdd" \
VINASIGN_STOCKAGE_CREER_CONTENEUR=true VINASIGN_COURRIELS_INTERVALLE=PT2S \
VINASIGN_CACHET_FOURNISSEUR=pkcs12 VINASIGN_CACHET_MAGASIN="$RACINE/infra/bacs-a-sable/icp/etat/cachet.p12" \
VINASIGN_CACHET_MOT_DE_PASSE="$(cat infra/bacs-a-sable/icp/etat/mot-de-passe.txt)" VINASIGN_ENVIRONNEMENT=bac-a-sable \
VINASIGN_HORODATAGE_URL="http://localhost:${VS_ICP_PORT:-28090}/tsa" VINASIGN_CONVERSION_URL="http://localhost:${VS_CONVERSION_PORT:-28030}" \
VINASIGN_DB_URL="jdbc:postgresql://localhost:${VINASIGN_DB_PORT}/${VINASIGN_DB_NOM}" \
  nohup "$JAVA21/bin/java" -jar serveur/target/vinasign-serveur-*.jar > serveur/target/serveur.log 2>&1 &
echo $! > serveur/target/serveur.pid
echo "… démarrage du serveur"
for _ in $(seq 1 90); do
  curl -sf "http://localhost:${VINASIGN_PORT}/actuator/health" > /dev/null && { echo "✓ serveur prêt sur le port ${VINASIGN_PORT}"; exit 0; }
  sleep 2
done
echo "❌ serveur non prêt ; fin du journal :"; tail -30 serveur/target/serveur.log | grep -iv 'password\|secret\|mot.de.passe'
exit 1
