#!/usr/bin/env bash
# Essais des scripts du cachet externe (VS-ADR-017), sans compte Azure ni réseau : autorité, certificats et jetons
# d'horodatage réels (OpenSSL) ; seuls az, curl, docker et deployer.sh sont remplacés, par des doublures posées dans PATH.
# Ce banc ne prouve pas le comportement d'Azure lui-même : la recette de docs/exploitation/cachet-externe.md le fait.
set -euo pipefail
RACINE="$(cd "$(dirname "$0")/../../.." && pwd)"
B="$(mktemp -d)"; trap 'rm -rf "$B"' EXIT
export B
mkdir -p "$B/bin" "$B/pki" "$B/ovh/secrets" "$B/travail"
N=0
reussit() { local nom="$1"; shift; "$@" > "$B/sortie" 2>&1 || { echo "✗ $nom"; cat "$B/sortie"; exit 1; }; N=$((N + 1)); echo "✓ $nom"; }
refuse() { # $1 nom, $2 extrait attendu du message, puis la commande
  local nom="$1" attendu="$2"; shift 2
  if "$@" > "$B/sortie" 2>&1; then echo "✗ $nom : accepté à tort"; exit 1; fi
  grep -qF "$attendu" "$B/sortie" || { echo "✗ $nom : autre motif"; cat "$B/sortie"; exit 1; }
  N=$((N + 1)); echo "✓ $nom"
}
contient() { grep -qF -- "$2" "$1" || { echo "✗ $1 ne contient pas « $2 »"; exit 1; }; }

# --- Assemblage Docker : par défaut rien ne change ; avec key-vault, plus rien de l'autorité de démonstration ----------
assemblage() { # fichiers compose du dépôt, environnement minimal ; rend la configuration du serveur en JSON
  env VINASIGN_VERSION=essai VINASIGN_DB_UTILISATEUR=u VINASIGN_DB_MDP=m VINASIGN_DB_MDP_APPLICATIF=m KEYCLOAK_DB_MDP=m KEYCLOAK_ADMIN=a \
    KEYCLOAK_ADMIN_MDP=m VINASIGN_AZURITE_CLE=c VINASIGN_CACHET_MOT_DE_PASSE=demo VINASIGN_JETONS_CLE_PRIVEE=j VINASIGN_CACHET_CLE=https://cle \
    VINASIGN_CACHET_CHAINE=$'-----BEGIN\nAA' VINASIGN_HORODATAGE_URL="${HORODATAGE-http://tsa}" VINASIGN_CONFIANCE_DB_MDP=m \
    VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE=http://pki.essai.test AZURE_TENANT_ID=t AZURE_CLIENT_ID=i AZURE_CLIENT_SECRET=s \
    docker compose --project-directory "$B/compose" "$@" config --no-env-resolution --format json
}
mkdir -p "$B/compose"; : > "$B/compose/.env.vinasign"
if docker compose version > /dev/null 2>&1; then
  HORODATAGE="" assemblage -f "$RACINE/deploy/ovh/docker-compose.yml" > "$B/defaut.json"
  assemblage -f "$RACINE/deploy/ovh/docker-compose.yml" -f "$RACINE/deploy/ovh/docker-compose.key-vault.yml" > "$B/coffre.json"
  reussit "assemblage Docker des deux cachets" python3 - "$B/defaut.json" "$B/coffre.json" <<'PY'
import json, sys
demo, coffre = (json.load(open(f))["services"]["serveur"] for f in sys.argv[1:])
assert demo["environment"]["VINASIGN_CACHET_FOURNISSEUR"] == "pkcs12" and len(demo["volumes"]) == 1
assert "icp" in demo["environment"]["VINASIGN_HORODATAGE_URL"] and "AZURE_CLIENT_SECRET" not in demo["environment"]
e = coffre["environment"]
assert e["VINASIGN_CACHET_FOURNISSEUR"] == "key-vault" and e["VINASIGN_HORODATAGE_URL"] == "http://tsa"
assert e["VINASIGN_CACHET_CHAINE"] == "-----BEGIN\nAA" and e["VINASIGN_CACHET_MOT_DE_PASSE"] == "" == e["VINASIGN_CACHET_MAGASIN"]
assert not coffre.get("volumes") and coffre["read_only"] and coffre["networks"].keys() == demo["networks"].keys()
PY
  # VinaSign Time (VS-ADR-018) : aucun port publié, aucune capacité, horloge sans droit de régler l'hôte.
  assemblage -f "$RACINE/deploy/ovh/docker-compose.yml" -f "$RACINE/deploy/ovh/docker-compose.confiance.yml" \
    -f "$RACINE/deploy/ovh/docker-compose.cachet-vina.yml" > "$B/time.json"
  reussit "assemblage Docker de VinaSign Time et du cachet Vina" python3 - "$B/time.json" <<'PY'
import json, sys
s = json.load(open(sys.argv[1]))["services"]
assert s["serveur"]["environment"]["VINASIGN_HORODATAGE_URL"] == "http://tsa"
assert s["serveur"]["environment"]["VINASIGN_CACHET_MAGASIN"] == "/cachet/cachet.p12"
assert [v["read_only"] for v in s["serveur"]["volumes"] if v["target"] == "/cachet"] == [True]
for nom in ("confiance", "horloge"):
    assert s[nom]["read_only"] and s[nom]["cap_drop"] == ["ALL"] and not s[nom].get("ports") and s[nom]["mem_limit"]
assert "-x" in s["horloge"]["entrypoint"]
PY
else
  echo "- assemblage Docker non contrôlé : docker compose absent"
fi

# --- Autorités et certificats ---------------------------------------------------------------------------------------
cd "$B/pki"
cat > ext.cnf <<'CNF'
[req]
distinguished_name=dn
[dn]
[ac]
basicConstraints=critical,CA:TRUE
keyUsage=critical,keyCertSign,cRLSign
subjectKeyIdentifier=hash
[cachet]
basicConstraints=CA:FALSE
keyUsage=critical,digitalSignature,nonRepudiation
authorityInfoAccess=OCSP;URI:http://ocsp.essai.test
[sans_revocation]
basicConstraints=CA:FALSE
keyUsage=critical,digitalSignature
[tsa]
basicConstraints=CA:FALSE
keyUsage=critical,digitalSignature
extendedKeyUsage=critical,timeStamping
[horodatage]
serial=$ENV::B/pki/serie
default_policy=1.2.3.4
digests=sha256
signer_digest=sha256
ess_cert_id_alg=sha256
CNF
echo 01 > serie
racine() { openssl req -x509 -newkey rsa:2048 -nodes -keyout "$1.key" -out "$1.pem" -days 3650 -subj "/CN=$2" -config ext.cnf -extensions ac 2>/dev/null; }
emettre() { # demande, émetteur, extensions, jours, sortie
  openssl x509 -req -in "$1" -CA "$2.pem" -CAkey "$2.key" -CAcreateserial -extfile ext.cnf -extensions "$3" -days "$4" -out "$5" 2>/dev/null
}
demander() { openssl req -new -newkey rsa:2048 -nodes -keyout "$1.key" -out "$1.csr" -subj "/CN=$2" -config ext.cnf 2>/dev/null; }
racine racine "Racine essai"; racine etrangere "Racine etrangere"
demander inter "AC emettrice essai"; emettre inter.csr racine ac 3000 inter.pem
demander tsa "Horodatage essai"; emettre tsa.csr racine tsa 3000 tsa.pem
demander tsaetr "Horodatage etranger"; emettre tsaetr.csr etrangere tsa 3000 tsaetr.pem
ancre() { openssl x509 -in "$1.pem" -outform DER | openssl base64 -A; echo; }
{ ancre racine; } > "$B/ancres"

# --- Doublures ------------------------------------------------------------------------------------------------------
cat > "$B/bin/az" <<'AZ'
#!/usr/bin/env bash
echo "$*" >> "$B/az.journal"
fichier() { while [ $# -gt 0 ]; do [ "$1" = "$O" ] && { echo "${2#@}"; return; }; shift; done; }
case "$*" in
  "keyvault show"*sku*) cat "$B/sku" ;;
  "keyvault show"*) echo "/subscriptions/x/vaults/coffre" ;;
  "keyvault certificate show"*kid*) echo "https://coffre.vault.azure.net/keys/cachet/0123456789abcdef0123456789abcdef" ;;
  "keyvault certificate show"*) [ -f "$B/existe" ] ;;
  "keyvault certificate create"*) O=--policy; cp "$(fichier "$@")" "$B/politique.json"
    openssl req -new -newkey rsa:3072 -nodes -keyout "$B/pki/coffre.key" -out "$B/pki/coffre.csr" -subj "/O=Essai/CN=Essai" -config "$B/pki/ext.cnf" 2>/dev/null ;;
  "keyvault certificate pending show"*) openssl req -in "$B/pki/coffre.csr" -outform DER | openssl base64 -A ;;
  "keyvault certificate pending merge"*) touch "$B/fusionne" ;;
  "ad sp create-for-rbac"*) echo '{"appId":"11111111-1111-1111-1111-111111111111","password":"SECRET-ESSAI","tenant":"22222222-2222-2222-2222-222222222222"}' ;;
  *) echo "az inattendu : $*" >&2; exit 9 ;;
esac
AZ
cat > "$B/bin/docker" <<'DK'
#!/usr/bin/env bash
cat > "$B/requete.sql"; cat "$B/ancres"
DK
cat > "$B/bin/curl" <<'CU'
#!/usr/bin/env bash
echo "$*" >> "$B/curl.journal"
sortie=""; corps=""; url=""
while [ $# -gt 0 ]; do case "$1" in
  -o) sortie="$2"; shift ;; --data|--data-binary) corps="${2#@}"; shift ;; --data-urlencode) case "$2" in client_secret@*) secret="${2#*@}" ;; esac; shift ;;
  --max-time|-w|-H|-d|--config) shift ;; https://*|http://*) url="$1" ;; esac; shift; done
case "$url" in
  https://login.microsoftonline.com/*) [ "$(cat "$secret")" = SECRET-ESSAI ] || exit 22; echo '{"access_token":"JETON-ESSAI"}' ;;
  */sign\?*) [ ! -f "$B/interdit" ] || exit 22
    python3 -c 'import base64,json,os,sys; v=json.load(open(sys.argv[1]))["value"]; open(os.environ["B"]+"/emp","wb").write(base64.urlsafe_b64decode(v+"="*(-len(v)%4)))' "$corps"
    openssl pkeyutl -sign -inkey "$B/pki/coffre.key" -pkeyopt digest:sha256 -in "$B/emp" -out "$B/sig"
    python3 -c 'import base64,json,os; print(json.dumps({"value":base64.urlsafe_b64encode(open(os.environ["B"]+"/sig","rb").read()).decode().rstrip("=")}))' ;;
  https://coffre.vault.azure.net/*) cat "$B/cle.json" ;;
  http://tsa*) t=tsa; [ "$url" = http://tsa.etrangere.test ] && t=tsaetr
    [ "$url" != http://tsa.redirige.test ] || { printf 301; exit 0; }
    (cd "$B/pki"; openssl ts -reply -config ext.cnf -section horodatage -queryfile "$corps" -signer "$t.pem" -inkey "$t.key" -out "$sortie" 2>/dev/null); printf 200 ;;
  *) echo "curl inattendu : $url" >&2; exit 9 ;;
esac
CU
chmod +x "$B"/bin/*
export PATH="$B/bin:$PATH" VINASIGN_CACHET_TRAVAIL="$B/travail"

# --- Demande, réception, droits (poste) -----------------------------------------------------------------------------
DEMANDER="$RACINE/infra/cachet-externe/demander-certificat.sh"
SUJET="C=CA, O=Société d'essai, CN=Société d'essai"
echo standard > "$B/sku"; refuse "coffre Standard refusé" "Premium" "$DEMANDER" demande coffre cachet "$SUJET"
echo Premium > "$B/sku"
refuse "sujet sans organisation refusé" "O= et CN=" "$DEMANDER" demande coffre cachet "CN=x"
touch "$B/existe"; refuse "certificat déjà présent : aucune nouvelle clé" "existe déjà" "$DEMANDER" demande coffre cachet "$SUJET"; rm "$B/existe"
reussit "demande créée et vérifiée" "$DEMANDER" demande coffre cachet "$SUJET"
python3 -c 'import json,sys; j=json.load(open(sys.argv[1])); k=j["keyProperties"]; assert k=={"exportable":False,"keyType":"RSA-HSM","keySize":3072,"reuseKey":False} and j["issuerParameters"]["name"]=="Unknown" and "Société" in j["x509CertificateProperties"]["subject"]' "$B/politique.json"
emettre coffre.csr inter cachet 365 cachet.pem; cat cachet.pem inter.pem > chaine.pem; cat inter.pem cachet.pem > envers.pem
refuse "chaîne à l'envers refusée" "n'est pas celui de la demande" "$DEMANDER" recevoir coffre cachet "$B/pki/envers.pem"
refuse "certificat sans son autorité refusé" "autorité émettrice" "$DEMANDER" recevoir coffre cachet "$B/pki/cachet.pem"
[ ! -f "$B/fusionne" ] || { echo "✗ fusion malgré un refus"; exit 1; }
reussit "certificat reçu et fusionné" "$DEMANDER" recevoir coffre cachet "$B/pki/chaine.pem"; [ -f "$B/fusionne" ]
reussit "identité limitée à la clé" "$DEMANDER" droits coffre cachet
contient "$B/az.journal" "--scopes /subscriptions/x/vaults/coffre/keys/cachet"
! grep -q SECRET-ESSAI "$B/sortie" "$B/travail/cachet.identite.json" || { echo "✗ secret affiché"; exit 1; }
[ "$(cat "$B/travail/azure-client-secret")" = SECRET-ESSAI ]
refuse "seconde identité refusée" "existe déjà" "$DEMANDER" droits coffre cachet

# --- Contrôle et bascule (serveur) ----------------------------------------------------------------------------------
cp "$RACINE/deploy/ovh/cachet-key-vault.sh" "$B/ovh/"; S="$B/ovh/cachet-key-vault.sh"
cat > "$B/ovh/deployer.sh" <<'DE'
#!/usr/bin/env bash
f="$(grep '^VINASIGN_CACHET_FOURNISSEUR=' "$B/ovh/.env.vinasign" | cut -d= -f2)"; echo "$1 $f" >> "$B/deploiements"
! { [ -f "$B/panne" ] && [ "$f" = key-vault ]; }
DE
chmod +x "$B/ovh/deployer.sh"; echo abc123 > "$B/ovh/.version-courante"
env_serveur() { cat > "$B/ovh/.env.vinasign" <<EOF
VINASIGN_DB_UTILISATEUR=vinasign
VINASIGN_CACHET_FOURNISSEUR=pkcs12
VINASIGN_CACHET_CLE=${CLE:-https://coffre.vault.azure.net/keys/cachet/0123456789abcdef0123456789abcdef}
VINASIGN_HORODATAGE_URL=${TSA:-http://tsa.essai.test,http://tsa2.essai.test}
AZURE_TENANT_ID=22222222-2222-2222-2222-222222222222
AZURE_CLIENT_ID=11111111-1111-1111-1111-111111111111
EOF
}
poser() { cat "$@" > "$B/ovh/secrets/cachet-chaine.pem"; }
env_serveur; poser chaine.pem; cp "$B/travail/azure-client-secret" "$B/ovh/secrets/"
echo '{"key":{"kty":"RSA-HSM"},"attributes":{"exportable":false}}' > "$B/cle.json"
reussit "configuration complète acceptée" "$S" verifier
contient "$B/requete.sql" "= 'ajout'"
[ ! -f "$B/deploiements" ] || { echo "✗ « verifier » a déployé"; exit 1; }
! grep -qE 'SECRET-ESSAI|JETON-ESSAI' "$B/curl.journal" || { echo "✗ secret sur la ligne de commande"; exit 1; }

ancre etrangere > "$B/ancres"; refuse "racine du cachet hors de la liste de confiance" "ne remonte à aucune ancre" "$S" verifier
: > "$B/ancres"; refuse "liste de confiance vide" "est vide" "$S" verifier; ancre racine > "$B/ancres"
poser cachet.pem; refuse "intermédiaire manquant" "ne remonte à aucune ancre" "$S" verifier
poser envers.pem; refuse "autorité en tête" "celui d'une autorité" "$S" verifier
emettre coffre.csr inter cachet 10 court.pem; poser court.pem inter.pem; refuse "certificat à moins de 30 jours de sa fin" "expire" "$S" verifier
emettre coffre.csr inter sans_revocation 365 sansrev.pem; poser sansrev.pem inter.pem; refuse "certificat sans révocation publiée" "ni OCSP" "$S" verifier
demander autre "Autre cle"; emettre autre.csr inter cachet 365 autre.pem; poser autre.pem inter.pem; refuse "certificat d'une autre clé" "ne correspond pas à la clé" "$S" verifier
poser chaine.pem inter.key; refuse "clé privée dans la chaîne" "clé privée" "$S" verifier; poser chaine.pem
echo '{"key":{"kty":"RSA"},"attributes":{}}' > "$B/cle.json"; refuse "clé logicielle" "RSA-HSM" "$S" verifier
echo '{"key":{"kty":"RSA-HSM"},"attributes":{"exportable":true}}' > "$B/cle.json"; refuse "clé exportable" "non exportable" "$S" verifier
echo '{"key":{"kty":"RSA-HSM"},"attributes":{"exportable":false}}' > "$B/cle.json"
touch "$B/interdit"; refuse "identité sans le droit de signer" "refuse de signer" "$S" verifier; rm "$B/interdit"
echo faux > "$B/ovh/secrets/azure-client-secret"; refuse "secret Azure refusé" "refuse l'identité" "$S" verifier; cp "$B/travail/azure-client-secret" "$B/ovh/secrets/"
CLE="https://coffre.vault.azure.net/keys/cachet" env_serveur; refuse "clé sans version" "<version>" "$S" verifier
TSA="http://vinasign-icp:28090/tsa" env_serveur; refuse "horodatage de démonstration" "autorité de démonstration" "$S" verifier
TSA="http://tsa.etrangere.test" env_serveur; refuse "horodatage hors de la liste de confiance" "Racine etrangere" "$S" verifier
TSA="http://tsa.redirige.test" env_serveur; refuse "horodatage redirigé" "sans réponse 200" "$S" verifier
env_serveur

touch "$B/panne"; refuse "bascule en échec : ancien cachet rétabli" "l'ancien est rétabli" "$S" activer; rm "$B/panne"
contient "$B/ovh/.env.vinasign" "VINASIGN_CACHET_FOURNISSEUR=pkcs12"
[ "$(tail -2 "$B/deploiements" | tr '\n' '|')" = "abc123 key-vault|abc123 pkcs12|" ]
reussit "mise en service" "$S" activer; contient "$B/ovh/.env.vinasign" "VINASIGN_CACHET_FOURNISSEUR=key-vault"
contient "$B/ovh/.env.vinasign" "AZURE_TENANT_ID="
reussit "retour à la démonstration" "$S" desactiver; contient "$B/ovh/.env.vinasign" "VINASIGN_CACHET_FOURNISSEUR=pkcs12"
echo "✓ $N essais des scripts du cachet externe"
