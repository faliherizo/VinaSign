#!/usr/bin/env bash
# Met VinaSign Time en service pour la démonstration (VS-163, VS-ADR-018), le contrôle ou l'écarte. Idempotent.
#
#   ./vinasign-time.sh activer      démarre le service, le contrôle, met son autorité sur la liste de confiance, puis le
#                                   place en tête des autorités d'horodatage ; l'autorité de démonstration reste en relais
#   ./vinasign-time.sh verifier     demande un jeton et contrôle ce qu'un vérificateur externe trouverait ; ne change rien
#   ./vinasign-time.sh desactiver   la plateforme horodate de nouveau par l'autorité de démonstration. Le service reste
#                                   démarré et son autorité reste de confiance : les documents déjà horodatés en dépendent
#
# Prérequis : image confiance-demonstration de la version courante (livrée par la CI) et bloc pki.* de nginx/vinasign.conf
# dans le Nginx central.
set -euo pipefail
cd "$(dirname "$0")"
RELAIS=http://vinasign-icp:28090/tsa
TSA=http://vinasign-confiance:8080/tsa
echec() { echo "❌ $*" >&2; exit 1; }
valeur() { grep -E "^$1=" .env.vinasign | cut -d= -f2- || true; }
poser() { # <variable> <valeur> : remplace ou ajoute, sans changer le mode 600
  local reste; reste="$(grep -vE "^$1=" .env.vinasign)"
  printf '%s\n%s=%s\n' "$reste" "$1" "$2" > .env.vinasign
}
redeployer() { ./deployer.sh "$(cat .version-courante)"; }

verifier() {
  local dossier adresse; dossier="$(mktemp -d)"; adresse="$(valeur VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE)"
  # shellcheck disable=SC2064
  trap "rm -rf '$dossier'" RETURN
  docker exec vinasign-confiance cat /etat/ac.pem > "$dossier/ac.pem" || { echo "service arrêté" >&2; return 1; }
  # La demande part du réseau interne, comme celles de la plateforme : /tsa n'est pas publié.
  head -c 64 /dev/urandom > "$dossier/donnees"
  openssl ts -query -data "$dossier/donnees" -sha256 -cert -out "$dossier/demande" 2>/dev/null
  docker exec -i vinasign-icp curl -s -H 'Content-Type: application/timestamp-query' --data-binary @- "$TSA" \
    < "$dossier/demande" > "$dossier/reponse" || { echo "TSA injoignable" >&2; return 1; }
  openssl ts -verify -data "$dossier/donnees" -in "$dossier/reponse" -CAfile "$dossier/ac.pem" >/dev/null 2>&1 \
    || { openssl ts -reply -in "$dossier/reponse" -text 2>/dev/null | grep -E '^Status' >&2; return 1; }
  curl -fsS "$adresse/ac/vinasign-time.cer" | openssl x509 -inform DER -out "$dossier/publie.pem" 2>/dev/null \
    || { echo "certificat non publié à $adresse" >&2; return 1; }
  cmp -s <(openssl x509 -in "$dossier/publie.pem" -outform DER) <(openssl x509 -in "$dossier/ac.pem" -outform DER) \
    || { echo "le certificat publié n'est pas celui du service" >&2; return 1; }
  curl -fsS "$adresse/crl/vinasign-time.crl" -o "$dossier/liste" || { echo "liste de révocation non publiée" >&2; return 1; }
  openssl crl -inform DER -in "$dossier/liste" -noout -CAfile "$dossier/ac.pem" 2>&1 | grep -q 'verify OK' \
    || { echo "liste de révocation non signée par l'autorité" >&2; return 1; }
  echo "✓ VinaSign Time : jeton vérifié, autorité et liste de révocation publiées à $adresse"
}
# Après un démarrage, chrony met une à deux minutes à retenir trois sources authentifiées : d'ici là, la TSA refuse.
attendre() {
  local fin=$((SECONDS + 300))
  until verifier 2>/dev/null; do [ $SECONDS -lt $fin ] || { verifier || true; return 1; }; sleep 10; done
}

case "${1:-}" in
  verifier) verifier || exit 1 ;;
  activer)
    docker image inspect "vinasign/confiance-demonstration:$(cat .version-courante)" >/dev/null 2>&1 \
      || echec "image confiance-demonstration absente de la version courante"
    [ -n "$(valeur VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE)" ] || poser VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE http://pki.vinasign.vinaitsolution.com
    poser VINASIGN_CONFIANCE_ACTIF true
    redeployer
    attendre || echec "VinaSign Time ne passe pas ses contrôles : la plateforme horodate toujours comme avant"
    ./ancre-demonstration.sh --vinasign-time
    ANCIENNE="$(valeur VINASIGN_HORODATAGE_URL)"
    poser VINASIGN_HORODATAGE_URL "$TSA,$RELAIS"
    redeployer || { poser VINASIGN_HORODATAGE_URL "$ANCIENNE"; redeployer; echec "bascule refusée, l'horodatage précédent est rétabli"; }
    attendre || echec "service en place, mais le contrôle échoue : l'autorité de démonstration prend le relais"
    echo "✓ la plateforme horodate par VinaSign Time" ;;
  desactiver)
    poser VINASIGN_HORODATAGE_URL ""
    redeployer
    echo "✓ la plateforme horodate par l'autorité de démonstration ; VinaSign Time reste démarré pour les documents existants" ;;
  *) echo "usage : $0 activer|verifier|desactiver" >&2; exit 2 ;;
esac
