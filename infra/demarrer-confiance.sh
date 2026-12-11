#!/usr/bin/env bash
# Services de confiance (confiance/, VS-ADR-010) sur un poste de DÉVELOPPEMENT, pour la console d'exploitation et la page
# /confiance de la démonstration. Rien n'est simulé : vraie TSA, vraie AC en ligne et vrai répondeur OCSP, clés dans un
# jeton SoftHSM2. Le matériel (certificats, jeton, PIN) est généré au premier lancement dans infra/confiance-locale/etat/,
# ignoré par git, et réutilisé ensuite ; la racine est une racine de développement, sans valeur hors de ce poste.
#
#   ./infra/demarrer-confiance.sh                 démarre (PID confiance/target/confiance.pid, journal confiance/target/confiance.log)
#   ./infra/demarrer-confiance.sh --regenerer     efface le matériel et le régénère
#   kill "$(cat confiance/target/confiance.pid)"  arrêt
#
# Ports : VINASIGN_CONFIANCE_PORT_INTERNE (8343, mTLS), VINASIGN_CONFIANCE_PORT_PUBLIC (8381). Prérequis : SoftHSM2
# (brew install softhsm), JDK 21 récent, base de infra/docker-compose.dev.yml démarrée, pandoc (politiques, facultatif).
# Le script source infra/confiance-locale/etat/plateforme.env : les variables que le serveur doit recevoir pour s'y relier
# (repris par infra/demarrer-plateforme.sh --avec-confiance).
set -euo pipefail
cd "$(dirname "$0")/.."
RACINE=$PWD; JAVA21=$(/usr/libexec/java_home -v 21)
ETAT="$RACINE/infra/confiance-locale/etat"
set -a; . ./.env; set +a
PORT_INTERNE="${VINASIGN_CONFIANCE_PORT_INTERNE:-8343}"; PORT_PUBLIC="${VINASIGN_CONFIANCE_PORT_PUBLIC:-8381}"
CLIENT=plateforme-locale
BIBLIOTHEQUE="${VINASIGN_PKCS11_BIBLIOTHEQUE:-$(ls /usr/local/lib/softhsm/libsofthsm2.so /opt/homebrew/lib/softhsm/libsofthsm2.so 2>/dev/null | head -1 || true)}"
[ -n "$BIBLIOTHEQUE" ] || { echo "❌ SoftHSM2 introuvable : brew install softhsm"; exit 1; }

if [ -f confiance/target/confiance.pid ] && kill -0 "$(cat confiance/target/confiance.pid)" 2>/dev/null; then
  echo "✓ services de confiance déjà démarrés (PID $(cat confiance/target/confiance.pid))"; exit 0
fi
[ "${1:-}" = --regenerer ] && rm -rf "$ETAT"
mkdir -p "$ETAT/jetons" && chmod 700 "$ETAT"
export SOFTHSM2_CONF="$ETAT/softhsm2.conf"
[ -f "$SOFTHSM2_CONF" ] || printf 'directories.tokendir = %s\nobjectstore.backend = file\nlog.level = ERROR\n' "$ETAT/jetons" > "$SOFTHSM2_CONF"

echo "… construction des services de confiance"
(cd confiance && JAVA_HOME="$JAVA21" mvn -q -DskipTests package \
  && JAVA_HOME="$JAVA21" mvn -q dependency:build-classpath -DincludeGroupIds=org.bouncycastle -Dmdep.outputFile="$ETAT/bouncycastle.cp")

# Jeton et configuration SunPKCS11 : l'emplacement est relu à chaque lancement (SoftHSM2 le dérive du jeton).
if [ ! -f "$ETAT/pin" ]; then
  (umask 077; openssl rand -hex 16 > "$ETAT/pin"; openssl rand -hex 16 > "$ETAT/so-pin")
  softhsm2-util --init-token --free --label vs-confiance-locale --pin "$(cat "$ETAT/pin")" --so-pin "$(cat "$ETAT/so-pin")" > /dev/null
fi
# Second jeton, celui de la plateforme : clés des cachets d'organisation générées par le serveur (VS-171).
if ! softhsm2-util --show-slots | grep -q 'Label: *vs-plateforme-locale'; then
  softhsm2-util --init-token --free --label vs-plateforme-locale --pin "$(cat "$ETAT/pin")" --so-pin "$(cat "$ETAT/so-pin")" > /dev/null
fi
PLATEFORME=$(softhsm2-util --show-slots | awk '/^Slot [0-9]+/{s=$2} /Label: *vs-plateforme-locale/{print s; exit}')
EMPLACEMENT=$(softhsm2-util --show-slots | awk '/^Slot [0-9]+/{s=$2} /Label: *vs-confiance-locale/{print s; exit}')
[ -n "$EMPLACEMENT" ] || { echo "❌ jeton vs-confiance-locale absent : relancer avec --regenerer"; exit 1; }
for nom in horodatage autorite statut generation; do
  printf 'name = vs-locale-%s\nlibrary = %s\nslot = %s\nattributes(generate, CKO_PRIVATE_KEY, *) = {\n  CKA_TOKEN = true\n  CKA_PRIVATE = true\n  CKA_SENSITIVE = true\n  CKA_EXTRACTABLE = false\n}\nattributes(generate, CKO_PUBLIC_KEY, *) = {\n  CKA_TOKEN = true\n}\n' \
    "$nom" "$BIBLIOTHEQUE" "$EMPLACEMENT" > "$ETAT/pkcs11-$nom.cfg"
done
sed -e "s/^name = .*/name = vs-plateforme-cachets/" -e "s/^slot = .*/slot = $PLATEFORME/" "$ETAT/pkcs11-generation.cfg" > "$ETAT/pkcs11-plateforme.cfg"
if [ ! -f "$ETAT/tsa-chaine.pem" ]; then
  echo "… génération du matériel de développement (racine, TSA, AC Signatures, OCSP, mTLS)"
  "$JAVA21/bin/java" -cp "$(cat "$ETAT/bouncycastle.cp")" infra/confiance-locale/GenererConfianceLocale.java \
    "$ETAT" "$ETAT/pkcs11-generation.cfg" "$ETAT/pin" "$CLIENT"
fi
# Politiques publiées (VS-200) : les vrais documents du dépôt, mis en PDF ; facultatif (pandoc et Chromium requis).
if [ ! -f "$ETAT/politiques/politiques.sha256" ] && command -v pandoc > /dev/null; then
  CHROME_BIN="${CHROME_BIN:-$(ls -d "$HOME"/Library/Caches/ms-playwright/chromium-*/chrome-mac*/Google\ Chrome\ for\ Testing.app/Contents/MacOS/Google\ Chrome\ for\ Testing 2>/dev/null | tail -1)}" \
    docs/conformite/politiques/publier.sh "$ETAT/politiques" > /dev/null || echo "⚠ politiques non publiées (pandoc ou Chromium)"
fi
POLITIQUES=()
for pdf in "$ETAT"/politiques/*.pdf; do
  [ -f "$pdf" ] && POLITIQUES+=("--vinasign.confiance.publication.politiques.$(basename "$pdf" .pdf)=$pdf")
done

# Base propre au service, dans le PostgreSQL du poste : base « <nom>_confiance », schéma « confiance ».
BASE_CONFIANCE="${VINASIGN_DB_NOM}_confiance"
psql_dev() { docker compose --env-file .env -f infra/docker-compose.dev.yml exec -T base psql -q -v ON_ERROR_STOP=1 -U "$VINASIGN_DB_UTILISATEUR" "$@"; }
psql_dev -d "$VINASIGN_DB_NOM" -tAc "SELECT 1 FROM pg_database WHERE datname = '$BASE_CONFIANCE'" | grep -q 1 \
  || psql_dev -d "$VINASIGN_DB_NOM" -c "CREATE DATABASE \"$BASE_CONFIANCE\""
psql_dev -d "$BASE_CONFIANCE" -c "SET client_min_messages = warning; CREATE SCHEMA IF NOT EXISTS confiance"

PUBLIQUE="http://localhost:$PORT_PUBLIC"
# Adresse portée par les certificats émis (AIA, CDP) : le domaine refuse un hôte de poste (localhost), elle reste donc un nom
# de domaine réservé aux essais (RFC 2606), non résolu ; les sondes et la plateforme lisent, elles, le connecteur public local.
VINASIGN_CONFIANCE_BD_URL="jdbc:postgresql://localhost:${VINASIGN_DB_PORT}/${BASE_CONFIANCE}?currentSchema=confiance" \
VINASIGN_CONFIANCE_BD_UTILISATEUR="$VINASIGN_DB_UTILISATEUR" VINASIGN_CONFIANCE_BD_MOT_DE_PASSE="$VINASIGN_DB_MDP" \
VINASIGN_CONFIANCE_TLS_CERTIFICAT="file:$ETAT/serveur.pem" VINASIGN_CONFIANCE_TLS_CLE="file:$ETAT/serveur-cle.pem" \
VINASIGN_CONFIANCE_TLS_AC_CLIENTS="file:$ETAT/ac-mtls.pem" VINASIGN_CONFIANCE_CLIENTS_AUTORISES="$CLIENT" \
VINASIGN_CONFIANCE_PORT_INTERNE="$PORT_INTERNE" VINASIGN_CONFIANCE_PORT_PUBLIC="$PORT_PUBLIC" \
VINASIGN_CONFIANCE_SITE="${VINASIGN_CONSOLE_SITE_CODE:-a}" \
VINASIGN_CONFIANCE_TSA_POLITIQUE="${VINASIGN_CONFIANCE_TSA_POLITIQUE:-1.3.6.1.4.1.32473.1.2}" \
VINASIGN_CONFIANCE_TSA_HORLOGE_NON_SURVEILLEE_TOLEREE=true \
VINASIGN_CONFIANCE_TSA_MODULE_PKCS11="$ETAT/pkcs11-horodatage.cfg" VINASIGN_CONFIANCE_TSA_PIN="$(cat "$ETAT/pin")" \
VINASIGN_CONFIANCE_TSA_ETIQUETTE=tsa-locale VINASIGN_CONFIANCE_TSA_CHAINE="$ETAT/tsa-chaine.pem" \
VINASIGN_CONFIANCE_TSA_EMPLACEMENT_CLE="SoftHSM2 du poste (développement)" \
VINASIGN_CONFIANCE_AC_MODULE_PKCS11="$ETAT/pkcs11-autorite.cfg" VINASIGN_CONFIANCE_AC_PIN="$(cat "$ETAT/pin")" \
VINASIGN_CONFIANCE_AC_POLITIQUE="${VINASIGN_CONFIANCE_AC_POLITIQUE:-1.3.6.1.4.1.32473.1.1}" \
VINASIGN_CONFIANCE_OCSP_MODULE_PKCS11="$ETAT/pkcs11-statut.cfg" VINASIGN_CONFIANCE_OCSP_PIN="$(cat "$ETAT/pin")" \
VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE="${VINASIGN_CONFIANCE_ADRESSE_PUBLICATION:-http://pki.vinasign.test}" \
VINASIGN_CONFIANCE_SONDES_ADRESSE="$PUBLIQUE" VINASIGN_CONFIANCE_SONDES_PREMIER=PT45S VINASIGN_CONFIANCE_SONDES_INTERVALLE=PT1M \
VINASIGN_CONFIANCE_CRL_VERIFICATION="${VINASIGN_CONFIANCE_CRL_VERIFICATION:-PT20S}" \
SOFTHSM2_CONF="$SOFTHSM2_CONF" \
  nohup "$JAVA21/bin/java" -jar confiance/target/vinasign-confiance-*.jar \
    --vinasign.confiance.autorite.autorites.signatures.etiquette=ac-signatures-locale \
    --vinasign.confiance.autorite.autorites.signatures.certificat="$ETAT/ac-signatures.pem" \
    --vinasign.confiance.autorite.autorites.signatures.condensat=SHA-256 \
    "--vinasign.confiance.autorite.autorites.signatures.emplacement-cle=SoftHSM2 du poste (développement)" \
    --vinasign.confiance.statut.repondeurs.signatures.etiquette=ocsp-signatures-locale \
    --vinasign.confiance.statut.repondeurs.signatures.chaine="$ETAT/ocsp-signatures.pem" \
    --vinasign.confiance.crl.autorites.signatures.periode=PT12H \
    --vinasign.confiance.crl.autorites.signatures.validite=P7D \
    --vinasign.confiance.publication.certificats.racine="$ETAT/racine.pem" \
    "--vinasign.confiance.publication.emplacements.racine=Hors ligne (racine de développement du poste)" \
    --vinasign.confiance.enregistrement.admissibles.signatures=cachet-organisation \
    "${POLITIQUES[@]}" \
  > confiance/target/confiance.log 2>&1 &
echo $! > confiance/target/confiance.pid

# Ce que le serveur doit recevoir pour s'y relier (sans secret : chemins seulement ; le PIN du jeton de la plateforme et
# la chaîne de l'AC sont lus par infra/demarrer-plateforme.sh dans etat/pin et etat/ac-signatures.pem).
cat > "$ETAT/plateforme.env" <<EOF
VINASIGN_CONSOLE_CONFIANCE_ACTIF=true
VINASIGN_CONFIANCE_URL_INTERNE=https://localhost:$PORT_INTERNE
VINASIGN_CONFIANCE_URL_PUBLIQUE=$PUBLIQUE
VINASIGN_CONFIANCE_PAQUET_SSL=confiancelocale
SPRING_SSL_BUNDLE_PEM_CONFIANCELOCALE_KEYSTORE_CERTIFICATE=file:$ETAT/client.pem
SPRING_SSL_BUNDLE_PEM_CONFIANCELOCALE_KEYSTORE_PRIVATEKEY=file:$ETAT/client-cle.pem
SPRING_SSL_BUNDLE_PEM_CONFIANCELOCALE_TRUSTSTORE_CERTIFICATE=file:$ETAT/ac-mtls.pem
VINASIGN_CACHETS_ACTIF=true
VINASIGN_CACHETS_INTERVALLE=PT20S
VINASIGN_CACHETS_MODULE_PKCS11=$ETAT/pkcs11-plateforme.cfg
SOFTHSM2_CONF=$SOFTHSM2_CONF
EOF
# Le délégué OCSP est signé par la clé de l'AC dans le jeton, mais hors du service (cérémonie de développement) : il est
# inscrit au registre des certificats émis de l'AC, comme le ferait la cérémonie, pour que le répondeur le dise « bon ».
inscrire_delegue() {
  local champs serie debut fin
  champs=$(openssl x509 -in "$ETAT/ocsp-signatures.pem" -noout -serial -dates -dateopt iso_8601)
  serie=$(sed -n 's/^serial=0*//p' <<< "$champs" | tr 'A-F' 'a-f')
  debut=$(sed -n 's/^notBefore=//p' <<< "$champs"); fin=$(sed -n 's/^notAfter=//p' <<< "$champs")
  psql_dev -d "$BASE_CONFIANCE" -c "INSERT INTO confiance.certificat_emis (autorite, numero, profil, debut, fin)
    VALUES ('signatures', '$serie', 'delegue-ocsp', '$debut', '$fin') ON CONFLICT DO NOTHING"
}
echo "… démarrage des services de confiance"
for _ in $(seq 1 60); do
  curl -sf -o /dev/null "$PUBLIQUE/sante" && { inscrire_delegue; echo "✓ services de confiance prêts : interne https://localhost:$PORT_INTERNE (mTLS), public $PUBLIQUE"; exit 0; }
  kill -0 "$(cat confiance/target/confiance.pid)" 2>/dev/null || break
  sleep 2
done
echo "❌ services de confiance non prêts ; fin du journal :"; tail -40 confiance/target/confiance.log | grep -iv 'password\|secret\|pin'
exit 1
