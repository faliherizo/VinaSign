#!/usr/bin/env bash
# Certificat de cachet d'une autorité externe, clé dans Azure Key Vault Premium (VS-ADR-017). Se lance sur le poste de la
# personne qui administre le coffre, après « az login ». La clé naît dans le HSM du coffre et n'en sort jamais.
#
#   ./demander-certificat.sh demande <coffre> <nom> <sujet>     clé RSA et demande PKCS#10, à remettre à l'autorité
#   ./demander-certificat.sh recevoir <coffre> <nom> <chaine>   certificat reçu (PEM, cachet en tête) : contrôle, puis fusion
#   ./demander-certificat.sh droits <coffre> <nom>              identité du serveur, limitée à cette seule clé
#
# Exemple de sujet : "C=CA, ST=Quebec, L=Ville, O=Raison sociale exacte, CN=Raison sociale exacte". L'autorité le confronte
# au registre des entreprises et peut imposer le sien. VINASIGN_CACHET_TAILLE : taille RSA, 3072 par défaut.
# Les fichiers produits vont dans travail/ (ignoré par git, 700).
set -euo pipefail
umask 077
ICI="$(cd "$(dirname "$0")" && pwd)"
TRAVAIL="${VINASIGN_CACHET_TRAVAIL:-$ICI/travail}"
echec() { echo "❌ $*" >&2; exit 1; }
usage() { sed -n '5,7p' "$0" | sed 's/^#  *//' >&2; exit 2; }

[ $# -ge 3 ] || usage
ACTION="$1"; COFFRE="$2"; NOM="$3"
[[ "$COFFRE" =~ ^[a-zA-Z][a-zA-Z0-9-]{2,23}$ ]] || echec "nom de coffre invalide : $COFFRE"
[[ "$NOM" =~ ^[a-zA-Z0-9-]{1,127}$ ]] || echec "nom de certificat invalide : $NOM"
mkdir -p "$TRAVAIL"
DEMANDE="$TRAVAIL/$NOM.csr"

cle_publique() { openssl pkey -pubin -outform DER | openssl dgst -sha256 -r | cut -d' ' -f1; }

demande() {
  local sujet="$1" taille="${VINASIGN_CACHET_TAILLE:-3072}" politique csr
  [[ "$taille" =~ ^(2048|3072|4096)$ ]] || echec "taille RSA invalide : $taille"
  [[ "$sujet" == *"O="* && "$sujet" == *"CN="* ]] || echec "le sujet doit porter au moins O= et CN="
  [ "$(az keyvault show --name "$COFFRE" --query properties.sku.name -o tsv | tr '[:upper:]' '[:lower:]')" = premium ] \
    || echec "le coffre $COFFRE n'est pas de niveau Premium : ses clés ne seraient pas dans un HSM"
  # Une seconde création ouvrirait une nouvelle version, et l'autorité certifierait une clé abandonnée.
  ! az keyvault certificate show --vault-name "$COFFRE" --name "$NOM" -o none 2>/dev/null || echec "$NOM existe déjà dans $COFFRE : choisir un autre nom"
  politique="$TRAVAIL/$NOM.politique.json"
  SUJET="$sujet" TAILLE="$taille" python3 -I - > "$politique" <<'PY'
import json, os
print(json.dumps({
    "issuerParameters": {"name": "Unknown"},
    "keyProperties": {"exportable": False, "keyType": "RSA-HSM", "keySize": int(os.environ["TAILLE"]), "reuseKey": False},
    "secretProperties": {"contentType": "application/x-pkcs12"},
    "x509CertificateProperties": {"subject": os.environ["SUJET"], "ekus": [], "keyUsage": ["digitalSignature", "nonRepudiation"]},
}, ensure_ascii=False, indent=1))
PY
  az keyvault certificate create --vault-name "$COFFRE" --name "$NOM" --policy "@$politique" -o none
  csr="$(az keyvault certificate pending show --vault-name "$COFFRE" --name "$NOM" --query csr -o tsv)"
  [ -n "$csr" ] || echec "le coffre n'a rendu aucune demande"
  { echo "-----BEGIN CERTIFICATE REQUEST-----"; fold -w 64 <<< "$csr"; echo "-----END CERTIFICATE REQUEST-----"; } > "$DEMANDE"
  openssl req -in "$DEMANDE" -noout -verify 2>/dev/null || echec "demande illisible ou mal signée : $DEMANDE"
  echo "✓ clé créée dans $COFFRE (HSM, non exportable) ; demande à remettre à l'autorité : $DEMANDE"
  openssl req -in "$DEMANDE" -noout -subject
}

recevoir() {
  local chaine="$1" kid
  [ -s "$chaine" ] || echec "fichier absent : $chaine"
  [ -s "$DEMANDE" ] || echec "demande absente : $DEMANDE (lancer « demande » sur ce poste)"
  openssl x509 -in "$chaine" -noout 2>/dev/null || echec "PEM attendu, certificat du cachet en tête : $chaine"
  [ "$(openssl x509 -in "$chaine" -noout -pubkey | cle_publique)" = "$(openssl req -in "$DEMANDE" -noout -pubkey | cle_publique)" ] \
    || echec "le premier certificat n'est pas celui de la demande : rien n'est fusionné"
  [ "$(grep -c 'BEGIN CERTIFICATE' "$chaine")" -ge 2 ] || echec "joindre au moins le certificat de l'autorité émettrice, après celui du cachet"
  az keyvault certificate pending merge --vault-name "$COFFRE" --name "$NOM" --file "$chaine" -o none
  kid="$(az keyvault certificate show --vault-name "$COFFRE" --name "$NOM" --query kid -o tsv)"
  cp "$chaine" "$TRAVAIL/cachet-chaine.pem"
  echo "✓ certificat fusionné ; à reporter sur le serveur :"
  echo "  VINASIGN_CACHET_CLE=$kid"
  echo "  secrets/cachet-chaine.pem ← $TRAVAIL/cachet-chaine.pem"
}

droits() {
  local coffre_id identite
  coffre_id="$(az keyvault show --name "$COFFRE" --query id -o tsv)"
  identite="$TRAVAIL/$NOM.identite.json"
  [ ! -e "$identite" ] || echec "$identite existe déjà : une identité a été créée ; la supprimer dans Entra ID avant d'en refaire une"
  # La réponse porte le secret : écrite en 600, jamais affichée. Portée : cette clé, pas le coffre.
  az ad sp create-for-rbac --name "vinasign-cachet-$NOM" --role "Key Vault Crypto User" --scopes "$coffre_id/keys/$NOM" --years 1 -o json --only-show-errors > "$identite" \
    || { rm -f "$identite"; echec "identité non créée"; }
  python3 -I - "$identite" "$TRAVAIL/azure-client-secret" <<'PY'
import json, sys
j = json.load(open(sys.argv[1]))
open(sys.argv[2], "w").write(j["password"])
print("✓ identité créée, valable un an ; à reporter sur le serveur :")
print("  AZURE_TENANT_ID=" + j["tenant"])
print("  AZURE_CLIENT_ID=" + j["appId"])
print("  secrets/azure-client-secret ← " + sys.argv[2] + " (à effacer du poste ensuite)")
del j["password"]
json.dump(j, open(sys.argv[1], "w"))
PY
}

case "$ACTION" in
  demande) [ $# -eq 4 ] || usage; demande "$4" ;;
  recevoir) [ $# -eq 4 ] || usage; recevoir "$4" ;;
  droits) [ $# -eq 3 ] || usage; droits ;;
  *) usage ;;
esac
