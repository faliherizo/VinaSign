#!/usr/bin/env bash
# Essai de l'image de démonstration de VinaSign Time, avant sa livraison (deployer-vinasign.yml) ou sur un poste.
#
#   deploy/ovh/confiance/essai.sh <image>
#
# Vrai PostgreSQL, vrai jeton SoftHSM2. Sans horloge mesurée, la TSA doit refuser : c'est vérifié d'abord. Le jeton est
# ensuite demandé avec la tolérance de laboratoire, pour ne pas dépendre de l'accès du poste aux serveurs NTS.
set -euo pipefail
IMAGE="${1:?image attendue}"
P="vs-essai-time-$$"; B="$(mktemp -d)"
nettoyer() { docker rm -f "$P-service" "$P-base" >/dev/null 2>&1 || true; docker volume rm "$P-etat" "$P-cachet" >/dev/null 2>&1 || true
  docker network rm "$P" >/dev/null 2>&1 || true; rm -rf "$B"; }
trap nettoyer EXIT
echec() { echo "✗ $*"; docker logs --tail 30 "$P-service" 2>&1 || true; exit 1; }
contient() { grep -q "$2" <<< "$1" || echec "$3"; }

docker run --rm --entrypoint chronyd "$IMAGE" --version | grep -q -- '+NTS' || echec "chronyd sans NTS"
docker run --rm --entrypoint chronyd "$IMAGE" -p -f /opt/demonstration/chrony.conf >/dev/null || echec "chrony.conf refusé"
echo "✓ chrony : NTS présent, configuration lue"

docker network create "$P" >/dev/null
docker run -d --name "$P-base" --network "$P" -e POSTGRES_PASSWORD=essai -e POSTGRES_DB=confiance postgres:16-alpine >/dev/null
# Par TCP : pendant l'initialisation, PostgreSQL ne répond que sur son socket, puis redémarre.
for _ in $(seq 60); do docker exec "$P-base" pg_isready -q -h 127.0.0.1 -U postgres -d confiance && break; sleep 1; done
docker exec "$P-base" psql -q -h 127.0.0.1 -U postgres -d confiance -c 'CREATE SCHEMA confiance' >/dev/null 2>&1 \
  || docker exec -e PGPASSWORD=essai "$P-base" psql -q -h 127.0.0.1 -U postgres -d confiance -c 'CREATE SCHEMA confiance'

lancer() { # <options docker…>
  docker rm -f "$P-service" >/dev/null 2>&1 || true
  docker run -d --name "$P-service" --network "$P" --read-only --cap-drop ALL --tmpfs /tmp:uid=10001,gid=10001,mode=700 \
    -v "$P-etat:/etat" -v "$P-cachet:/cachet" -p 127.0.0.1::8080 \
    -e VINASIGN_CONFIANCE_BD_URL="jdbc:postgresql://$P-base:5432/confiance?currentSchema=confiance" \
    -e VINASIGN_CONFIANCE_BD_UTILISATEUR=postgres -e VINASIGN_CONFIANCE_BD_MOT_DE_PASSE=essai \
    -e VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE=http://pki.essai.test "$@" "$IMAGE" >/dev/null
  for _ in $(seq 60); do
    PORT="$(docker port "$P-service" 8080 2>/dev/null | head -1 | sed 's/.*://')"
    [ -n "$PORT" ] && curl -sf -o /dev/null "http://127.0.0.1:$PORT/sante" && return 0
    sleep 2
  done
  echec "service non prêt"
}
demander() {
  curl -s -H 'Content-Type: application/timestamp-query' --data-binary @"$B/demande" "http://127.0.0.1:$PORT/tsa" > "$B/reponse"
  openssl ts -reply -in "$B/reponse" -text 2>/dev/null || true
}
verifier_jeton() { openssl ts -verify -data "$B/donnees" -in "$B/reponse" -CAfile "$B/ac.pem" >/dev/null 2>&1; }
LABORATOIRE=(-e VINASIGN_CONFIANCE_HORODATAGE_HORLOGE_CHRONYC= -e VINASIGN_CONFIANCE_HORODATAGE_HORLOGENONSURVEILLEETOLEREE=true)
echo essai > "$B/donnees"; openssl ts -query -data "$B/donnees" -sha256 -cert -out "$B/demande" 2>/dev/null

lancer
contient "$(demander)" "time source not available" "un jeton est émis sans horloge mesurée"
echo "✓ sans horloge mesurée, aucun jeton"
docker exec "$P-service" cat /etat/ac.pem > "$B/ac.pem"; docker exec "$P-service" cat /etat/tsa-chaine.pem > "$B/tsa.pem"
contient "$(openssl x509 -in "$B/tsa.pem" -noout -text)" "http://pki.essai.test/crl/vinasign-time.crl" "adresse de révocation absente du certificat"

docker cp -q "$P-service:/cachet/cachet.p12" "$B/cachet.p12"; docker exec "$P-service" cat /etat/ac-signatures.pem > "$B/ac-signatures.pem"
openssl pkcs12 -in "$B/cachet.p12" -nokeys -clcerts -passin "pass:$(docker exec "$P-service" cat /etat/cachet-mot-de-passe)" 2>/dev/null \
  | openssl x509 -out "$B/cachet.pem" || echec "magasin du cachet illisible"
openssl verify -CAfile "$B/ac-signatures.pem" "$B/cachet.pem" >/dev/null || echec "cachet non émis par l'autorité Vina"
detail="$(openssl x509 -in "$B/cachet.pem" -noout -text)"
contient "$detail" "http://pki.essai.test/crl/signatures.crl" "adresse de révocation absente du cachet"
contient "$detail" "Digital Signature, Non Repudiation" "usages du cachet"
echo "✓ cachet émis par l'autorité Vina de démonstration"

lancer "${LABORATOIRE[@]}"
demander > /dev/null; verifier_jeton || echec "jeton invalide"
echo "✓ jeton vérifié avec la seule autorité de démonstration"
for _ in $(seq 30); do curl -sf -o "$B/liste" "http://127.0.0.1:$PORT/crl/vinasign-time.crl" && break; sleep 2; done
openssl crl -inform DER -in "$B/liste" -noout -CAfile "$B/ac.pem" 2>&1 | grep -q 'verify OK' || echec "liste de révocation invalide"
curl -sf -o "$B/liste" "http://127.0.0.1:$PORT/crl/signatures.crl" || echec "liste de l'autorité du cachet absente"
openssl crl -inform DER -in "$B/liste" -noout -CAfile "$B/ac-signatures.pem" 2>&1 | grep -q 'verify OK' || echec "liste du cachet invalide"
echo "✓ listes de révocation publiées et signées"
docker exec "$P-service" cat /etat/ac.pem | cmp -s - "$B/ac.pem" || echec "l'autorité a changé au redémarrage"
docker cp -q "$P-service:/cachet/cachet.p12" "$B/apres.p12"; cmp -s "$B/cachet.p12" "$B/apres.p12" || echec "le cachet a changé au redémarrage"
echo "✓ autorité conservée au redémarrage"

docker exec "$P-service" rm /etat/pret; docker rm -f "$P-service" >/dev/null
if sortie="$(docker run --rm -v "$P-etat:/etat" -e VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE=http://pki.essai.test "$IMAGE" 2>&1)"; then echec "un volume incomplet a été accepté"; fi
contient "$sortie" "rien n'est écrasé" "refus d'un volume incomplet sans explication"
echo "✓ volume incomplet refusé, rien n'est écrasé"
