#!/usr/bin/env bash
# Cachet d'une autorité externe, clé dans Azure Key Vault (VS-ADR-017) : contrôle, mise en service, retour arrière.
#
#   ./cachet-key-vault.sh verifier     contrôle tout sans rien changer au service
#   ./cachet-key-vault.sh activer      refait les contrôles, puis redémarre la version courante avec ce cachet
#   ./cachet-key-vault.sh desactiver   revient au cachet de l'autorité de démonstration
#
# Attendus : dans .env.vinasign, VINASIGN_CACHET_CLE, VINASIGN_HORODATAGE_URL, AZURE_TENANT_ID et AZURE_CLIENT_ID ; dans
# secrets/ (600), cachet-chaine.pem (cachet en tête, puis l'autorité émettrice) et azure-client-secret.
# Procédure complète : docs/exploitation/cachet-externe.md.
set -euo pipefail
umask 077
ICI="$(cd "$(dirname "$0")" && pwd)"
cd "$ICI"
PREAVIS_S=$((30 * 86400))
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
echec() { echo "❌ $*" >&2; exit 1; }
valeur() { grep -E "^$1=" .env.vinasign | tail -1 | cut -d= -f2-; }
exiger() { local v; v="$(valeur "$1" || true)"; [ -n "$v" ] || echec "$1 absent de .env.vinasign"; printf '%s' "$v"; }

# Liste de confiance en vigueur : la dernière opération de chaque ancre est un ajout.
lire_ancres() {
  docker exec -i vinasign-db psql -qtA -v ON_ERROR_STOP=1 -U "$(valeur VINASIGN_DB_UTILISATEUR)" -d vinasign > "$TMP/ancres.txt" <<'SQL'
SELECT translate(encode(a.certificat, 'base64'), E'\n', '') FROM ancre_confiance a
 WHERE (SELECT m.operation FROM liste_confiance_modification m WHERE m.empreinte = a.empreinte ORDER BY m.version DESC LIMIT 1) = 'ajout';
SQL
  : > "$TMP/ancres.pem"
  while read -r b64; do
    [ -z "$b64" ] || { echo "-----BEGIN CERTIFICATE-----"; fold -w 64 <<< "$b64"; echo "-----END CERTIFICATE-----"; } >> "$TMP/ancres.pem"
  done < "$TMP/ancres.txt"
  [ -s "$TMP/ancres.pem" ] || echec "la liste de confiance est vide"
}

verifier_chaine() {
  local leaf="$TMP/cachet.pem" texte
  [ -s secrets/cachet-chaine.pem ] || echec "secrets/cachet-chaine.pem absent"
  ! grep -q 'PRIVATE KEY' secrets/cachet-chaine.pem || echec "secrets/cachet-chaine.pem contient une clé privée : seuls des certificats y ont leur place"
  openssl x509 -in secrets/cachet-chaine.pem -out "$leaf" 2>/dev/null || echec "secrets/cachet-chaine.pem illisible"
  texte="$(openssl x509 -in "$leaf" -noout -text)"
  grep -q 'Public Key Algorithm: rsaEncryption' <<< "$texte" || echec "clé RSA attendue (celle que crée demander-certificat.sh)"
  ! grep -q 'CA:TRUE' <<< "$texte" || echec "le premier certificat est celui d'une autorité : mettre celui du cachet en tête"
  grep -A1 'X509v3 Key Usage' <<< "$texte" | grep -qE 'Digital Signature|Non Repudiation' || echec "le certificat ne permet pas de signer"
  grep -qE 'OCSP - URI:http|URI:http.*\.crl' <<< "$texte" || echec "ni OCSP ni liste de révocation dans le certificat : la signature ne se vérifierait pas à long terme"
  openssl x509 -in "$leaf" -noout -checkend "$PREAVIS_S" > /dev/null || echec "le certificat expire dans moins de 30 jours, ou est expiré"
  openssl verify -no-CApath -no-CAstore -partial_chain -CAfile "$TMP/ancres.pem" -untrusted secrets/cachet-chaine.pem "$leaf" > /dev/null 2>&1 \
    || echec "le cachet ne remonte à aucune ancre de la liste de confiance : ajouter d'abord la racine à l'écran « Liste de confiance » (ou compléter la chaîne)"
  echo "✓ certificat : $(openssl x509 -in "$leaf" -noout -subject -nameopt RFC2253,-esc_msb,utf8), fin $(openssl x509 -in "$leaf" -noout -enddate | cut -d= -f2)"
}

# Même signature d'essai que le serveur à son démarrage, mais avant de l'arrêter. Secret et jeton ne passent que par
# l'entrée standard de curl et des fichiers 600, jamais par la ligne de commande.
verifier_coffre() {
  local cle locataire client
  cle="$(exiger VINASIGN_CACHET_CLE)"; locataire="$(exiger AZURE_TENANT_ID)"; client="$(exiger AZURE_CLIENT_ID)"
  [[ "$cle" =~ ^https://[a-zA-Z0-9-]+\.vault\.azure\.net/keys/[a-zA-Z0-9-]+/[0-9a-f]{32}$ ]] || echec "VINASIGN_CACHET_CLE : https://<coffre>.vault.azure.net/keys/<nom>/<version> attendu"
  [[ "$locataire" =~ ^[0-9a-fA-F-]{36}$ && "$client" =~ ^[0-9a-fA-F-]{36}$ ]] || echec "AZURE_TENANT_ID et AZURE_CLIENT_ID : identifiants UUID attendus"
  [ -s secrets/azure-client-secret ] || echec "secrets/azure-client-secret absent"
  printf '%s' "$(cat secrets/azure-client-secret)" > "$TMP/secret"
  curl -fsS --max-time 20 "https://login.microsoftonline.com/$locataire/oauth2/v2.0/token" --data-urlencode "client_id=$client" \
    --data-urlencode "client_secret@$TMP/secret" --data-urlencode "scope=https://vault.azure.net/.default" -d grant_type=client_credentials > "$TMP/jeton.json" \
    || echec "Azure refuse l'identité du serveur (secret expiré ?)"
  python3 -I -c 'import json,sys; print("header = \"Authorization: Bearer %s\"" % json.load(open(sys.argv[1]))["access_token"])' "$TMP/jeton.json" > "$TMP/curl.cfg"
  curl -fsS --max-time 20 --config "$TMP/curl.cfg" "$cle?api-version=7.4" > "$TMP/cle.json" || echec "clé illisible dans le coffre : droits ou pare-feu du coffre"
  python3 -I -c 'import json,sys; j=json.load(open(sys.argv[1])); sys.exit(0 if j["key"]["kty"]=="RSA-HSM" and not j["attributes"].get("exportable") else 1)' "$TMP/cle.json" \
    || echec "la clé doit être RSA-HSM et non exportable"
  printf 'VinaSign : essai du cachet' > "$TMP/essai"
  openssl dgst -sha256 -binary "$TMP/essai" | python3 -I -c 'import base64,json,sys; print(json.dumps({"alg":"RS256","value":base64.urlsafe_b64encode(sys.stdin.buffer.read()).decode().rstrip("=")}))' > "$TMP/demande.json"
  curl -fsS --max-time 20 --config "$TMP/curl.cfg" -H 'Content-Type: application/json' --data "@$TMP/demande.json" "$cle/sign?api-version=7.4" > "$TMP/signature.json" \
    || echec "le coffre refuse de signer : rôle « Key Vault Crypto User » attendu sur la clé"
  python3 -I -c 'import base64,json,sys; v=json.load(open(sys.argv[1]))["value"]; sys.stdout.buffer.write(base64.urlsafe_b64decode(v+"="*(-len(v)%4)))' "$TMP/signature.json" > "$TMP/signature.bin"
  openssl x509 -in "$TMP/cachet.pem" -noout -pubkey > "$TMP/publique.pem"
  openssl dgst -sha256 -verify "$TMP/publique.pem" -signature "$TMP/signature.bin" "$TMP/essai" > /dev/null 2>&1 || echec "le certificat ne correspond pas à la clé du coffre"
  echo "✓ coffre : la clé signe, et le certificat est bien le sien"
}

verifier_horodatage() {
  local adresses adresse
  adresses="$(exiger VINASIGN_HORODATAGE_URL)"
  ! grep -q 'vinasign-icp' <<< "$adresses" || echec "VINASIGN_HORODATAGE_URL désigne encore l'autorité de démonstration"
  openssl ts -query -data "$TMP/essai" -sha256 -cert -out "$TMP/ts.tsq" 2>/dev/null
  for adresse in ${adresses//,/ }; do
    # Sans suivre les redirections : le serveur ne les suit pas non plus.
    [ "$(curl -sS --max-time 20 -o "$TMP/ts.tsr" -w '%{http_code}' -H 'Content-Type: application/timestamp-query' --data-binary "@$TMP/ts.tsq" "$adresse")" = 200 ] \
      || echec "horodatage sans réponse 200 : $adresse"
    openssl ts -reply -in "$TMP/ts.tsr" -token_out -out "$TMP/ts.der" 2>/dev/null || echec "jeton d'horodatage illisible : $adresse"
    openssl pkcs7 -inform DER -in "$TMP/ts.der" -print_certs -out "$TMP/ts.pem" 2>/dev/null || echec "jeton d'horodatage sans certificat : $adresse"
    openssl ts -verify -queryfile "$TMP/ts.tsq" -in "$TMP/ts.tsr" -partial_chain -CAfile "$TMP/ancres.pem" -untrusted "$TMP/ts.pem" > /dev/null 2>&1 \
      || echec "l'horodatage ne remonte à aucune ancre de la liste de confiance ($adresse). Émetteurs joints au jeton : $(openssl crl2pkcs7 -nocrl -certfile "$TMP/ts.pem" | openssl pkcs7 -print_certs -noout | grep '^issuer' | sort -u | tr '\n' ' ')"
    echo "✓ horodatage : $adresse"
  done
}

verifier() { lire_ancres; verifier_chaine; verifier_coffre; verifier_horodatage; echo "✓ prêt : « $0 activer » met ce cachet en service"; }

poser_fournisseur() {
  grep -vE '^VINASIGN_CACHET_FOURNISSEUR=' .env.vinasign > "$TMP/env"
  echo "VINASIGN_CACHET_FOURNISSEUR=$1" >> "$TMP/env"
  cat "$TMP/env" > .env.vinasign
}
# deployer.sh ne revient en arrière que d'une version à l'autre : à version égale, c'est ici que l'on rétablit le cachet.
basculer() {
  local ancien version
  version="$(cat .version-courante)"
  ancien="$(valeur VINASIGN_CACHET_FOURNISSEUR || true)"; ancien="${ancien:-pkcs12}"
  poser_fournisseur "$1"
  if ! ./deployer.sh "$version"; then
    echo "↩ échec : retour au cachet « $ancien »" >&2
    poser_fournisseur "$ancien"
    ./deployer.sh "$version" || echec "le service ne redémarre pas avec l'ancien cachet : intervention nécessaire"
    echec "cachet « $1 » non mis en service ; l'ancien est rétabli"
  fi
  echo "✓ cachet en service : $1"
}

[ -f .env.vinasign ] || echec "deploy/ovh/.env.vinasign absent"
case "${1:-}" in
  verifier) verifier ;;
  activer) verifier; basculer key-vault ;;
  desactiver) basculer pkcs12 ;;
  *) sed -n '4,6p' "$0" | sed 's/^#  *//' >&2; exit 2 ;;
esac
