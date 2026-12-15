#!/usr/bin/env bash
# Fait sceller la démonstration par le certificat de Vina (VS-ADR-019), au lieu de celui du « bac à sable ». Idempotent.
#
#   ./cachet-vina.sh activer      contrôle le cachet, met son autorité sur la liste de confiance, puis bascule
#   ./cachet-vina.sh verifier     contrôle le cachet et ce qu'un vérificateur externe trouverait ; ne change rien
#   ./cachet-vina.sh desactiver   revient au cachet « bac à sable ». L'autorité Vina reste de confiance et publiée : les
#                                 documents déjà scellés en dépendent
#
# Prérequis : VinaSign Time en service (vinasign-time.sh), bloc pki.* de nginx/vinasign.conf dans le Nginx central. Aucun
# lecteur PDF ne connaît cette autorité : pour une reconnaissance par Adobe, voir cachet-key-vault.sh (VS-ADR-017).
set -euo pipefail
cd "$(dirname "$0")"
echec() { echo "❌ $*" >&2; exit 1; }
valeur() { grep -E "^$1=" .env.vinasign | cut -d= -f2- || true; }
poser() { local reste; reste="$(grep -vE "^$1=" .env.vinasign)"; printf '%s\n%s=%s\n' "$reste" "$1" "$2" > .env.vinasign; }
redeployer() { ./deployer.sh "$(cat .version-courante)"; }

verifier() {
  local dossier adresse; dossier="$(mktemp -d)"; adresse="$(valeur VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE)"
  # shellcheck disable=SC2064
  trap "rm -rf '$dossier'" RETURN
  docker exec vinasign-confiance cat /etat/ac-signatures.pem > "$dossier/ac.pem" || { echo "cachet absent du service" >&2; return 1; }
  docker exec vinasign-confiance cat /etat/cachet.pem > "$dossier/cachet.pem" || return 1
  curl -fsS "$adresse/ac/signatures.cer" -o "$dossier/publie.cer" || { echo "certificat non publié à $adresse" >&2; return 1; }
  cmp -s "$dossier/publie.cer" <(openssl x509 -in "$dossier/ac.pem" -outform DER) || { echo "certificat publié différent" >&2; return 1; }
  curl -fsS "$adresse/crl/signatures.crl" -o "$dossier/liste" || { echo "liste de révocation non publiée" >&2; return 1; }
  openssl crl -inform DER -in "$dossier/liste" -out "$dossier/liste.pem"
  openssl verify -crl_check -CAfile "$dossier/ac.pem" -CRLfile "$dossier/liste.pem" "$dossier/cachet.pem" >/dev/null \
    || { echo "cachet révoqué, expiré ou d'une autre autorité" >&2; return 1; }
  echo "✓ cachet valide et non révoqué : $(openssl x509 -in "$dossier/cachet.pem" -noout -subject -nameopt utf8,sep_comma_plus_space)"
}

case "${1:-}" in
  verifier) verifier || exit 1 ;;
  activer)
    ANCIEN="$(valeur VINASIGN_CACHET_FOURNISSEUR)"
    [ "$ANCIEN" != key-vault ] || echec "un certificat externe est en service : cachet-key-vault.sh desactiver d'abord"
    verifier || echec "rien n'est changé"
    ./ancre-demonstration.sh --cachet-vina
    poser VINASIGN_CACHET_FOURNISSEUR vina
    redeployer || { poser VINASIGN_CACHET_FOURNISSEUR "${ANCIEN:-pkcs12}"; redeployer; echec "bascule refusée, le cachet précédent est rétabli"; }
    echo "✓ la plateforme scelle avec le certificat de Vina" ;;
  desactiver)
    poser VINASIGN_CACHET_FOURNISSEUR pkcs12; redeployer
    echo "✓ la plateforme scelle de nouveau avec le cachet « bac à sable »" ;;
  *) echo "usage : $0 activer|verifier|desactiver" >&2; exit 2 ;;
esac
