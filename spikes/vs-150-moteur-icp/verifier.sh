#!/usr/bin/env bash
# Spike VS-150 : démarre l'ICP d'essai sur SoftHSM2, puis l'éprouve avec des outils indépendants.
# Chaque contrôle écrit « OK » ou « ÉCHEC » dans /sortie/resultats.txt ; le script échoue si un contrôle échoue.
set -uo pipefail
T="$HOME" S=/sortie BASE=http://confiance.vinasign.test:8080 MODULE=/usr/lib/softhsm/libsofthsm2.so
RES="$S/resultats.txt"; : > "$RES"
echecs=0
verdict() { # verdict <nom> <commande…>
  local nom="$1"; shift
  if "$@" >> "$S/details.log" 2>&1; then echo "OK     $nom" | tee -a "$RES"; else echo "ÉCHEC  $nom" | tee -a "$RES"; echecs=$((echecs+1)); fi
}
section() { echo -e "\n===== $1" | tee -a "$S/details.log"; }

# --- SoftHSM2 : jeton neuf, PIN tirés au hasard pour cette exécution (jamais dans le dépôt ni dans la ligne de commande Java)
export SOFTHSM2_CONF="$T/softhsm2.conf"
mkdir -p "$T/jetons"; echo "directories.tokendir = $T/jetons" > "$SOFTHSM2_CONF"
PIN=$(openssl rand -hex 8); SO=$(openssl rand -hex 8)
slot=$(softhsm2-util --init-token --free --label vinasign-essai --pin "$PIN" --so-pin "$SO" | grep -o 'slot [0-9]*' | awk '{print $2}')
cat > "$T/pkcs11.cfg" <<EOF
name = SoftHSM
library = $MODULE
slot = $slot
attributes(generate, CKO_PRIVATE_KEY, *) = {
  CKA_TOKEN = true
  CKA_PRIVATE = true
  CKA_SENSITIVE = true
  CKA_EXTRACTABLE = false
}
attributes(generate, CKO_PUBLIC_KEY, *) = {
  CKA_TOKEN = true
}
EOF

section "Démarrage"
SPIKE_PIN="$PIN" java -jar /spike/spike-icp.jar servir "$T/pkcs11.cfg" "$S" 8080 "$BASE" > "$S/serveur.log" 2>&1 &
pid=$!
for _ in $(seq 1 120); do curl -sf "$BASE/sante" >/dev/null && break; sleep 0.5; done
cat "$S/serveur.log"
cd "$S"
cat racine.pem > chaine-complete.pem; cat ac-signatures.pem ac-infrastructure.pem >> chaine-complete.pem

section "1. Clés : générées dans le module, non extractibles"
verdict "aucune clé d'autorité exportable par Java (getEncoded() nul)" bash -c '! grep -q EXPORTABLE extraction.txt && cat extraction.txt'
pkcs11-tool --module "$MODULE" --slot "$slot" --login --pin "$PIN" --list-objects --type privkey > cles.txt 2>&1
verdict "7 clés privées d'autorité dans le jeton, toutes « never extractable »" bash -c \
  'cat cles.txt; [ "$(grep -c "^Private Key Object" cles.txt)" = 7 ] && [ "$(grep -c "never extractable" cles.txt)" = 7 ]'

section "2. Horodatage RFC 3161"
echo "document d'essai VS-150" > document.txt
openssl ts -query -data document.txt -sha256 -cert -out requete.tsq
curl -sf -H 'Content-Type: application/timestamp-query' --data-binary @requete.tsq "$BASE/tsa" -o reponse.tsr
openssl ts -reply -in reponse.tsr -text > reponse.txt 2>&1; cat reponse.txt >> details.log
verdict "openssl ts -verify : jeton valide jusqu'à la racine" \
  openssl ts -verify -data document.txt -in reponse.tsr -CAfile racine.pem -untrusted ac-infrastructure.pem
verdict "politique, nonce et précision présents" bash -c 'grep -q "Policy OID: 1.3.6.1.4.1.32473.1.2" reponse.txt && grep -q "Nonce: 0x" reponse.txt && grep -q "Accuracy:" reponse.txt'
verdict "certificat de la TSA : EKU timeStamping critique" bash -c \
  'openssl x509 -in tsa.pem -noout -text | grep -A1 "Extended Key Usage: critical" | grep -q "Time Stamping"'
openssl ts -query -data document.txt -sha1 -out requete-sha1.tsq
curl -sf -H 'Content-Type: application/timestamp-query' --data-binary @requete-sha1.tsq "$BASE/tsa" -o reponse-sha1.tsr
verdict "SHA-1 refusé (rejection, badAlg)" bash -c 'openssl ts -reply -in reponse-sha1.tsr -text | tee -a details.log | grep -q "Status: Rejected" && openssl ts -reply -in reponse-sha1.tsr -text | grep -qi "unrecognized or unsupported algorithm"'
curl -sf -X POST --data 150 "$BASE/essai/ecart"
curl -sf -H 'Content-Type: application/timestamp-query' --data-binary @requete.tsq "$BASE/tsa" -o reponse-ecart.tsr
curl -sf -X POST --data 0 "$BASE/essai/ecart"
verdict "écart d'horloge de 150 ms : refus (timeNotAvailable)" bash -c 'openssl ts -reply -in reponse-ecart.tsr -text | tee -a details.log | grep -q "Status: Rejected" && openssl ts -reply -in reponse-ecart.tsr -text | grep -qi "time source"'
verdict "type de contenu erroné refusé (415)" bash -c '[ "$(curl -s -o /dev/null -w "%{http_code}" -H "Content-Type: text/plain" --data-binary @requete.tsq '"$BASE"'/tsa)" = 415 ]'

section "3. OCSP"
verdict "TSA : good, signature du délégué vérifiée" bash -c 'openssl ocsp -issuer ac-infrastructure.pem -cert tsa.pem -url '"$BASE"'/ocsp -CAfile chaine-complete.pem -respout ocsp-bon.der 2>&1 | tee ocsp-bon.txt; grep -q "tsa.pem: good" ocsp-bon.txt && grep -q "Response verify OK" ocsp-bon.txt'
verdict "certificat révoqué : revoked (keyCompromise)" bash -c 'openssl ocsp -issuer ac-signatures.pem -cert revoque.pem -url '"$BASE"'/ocsp -CAfile chaine-complete.pem 2>&1 | tee ocsp-revoque.txt; grep -q "revoked" ocsp-revoque.txt && grep -qi "keyCompromise" ocsp-revoque.txt'
verdict "numéro jamais émis : unknown, jamais good" bash -c 'openssl ocsp -issuer ac-signatures.pem -serial 0x123456789 -url '"$BASE"'/ocsp -CAfile chaine-complete.pem 2>&1 | tee ocsp-inconnu.txt; grep -q ": unknown" ocsp-inconnu.txt'

section "4. CRL"
for ac in racine ac-signatures ac-infrastructure; do
  verdict "CRL $ac : signature valide" bash -c "openssl crl -inform DER -in $ac.crl -CAfile chaine-complete.pem -noout 2>&1 | grep -q 'verify OK'"
done
verdict "CRL ac-signatures : contient le certificat révoqué" bash -c \
  "openssl crl -inform DER -in ac-signatures.crl -noout -text | grep -qi \"\$(openssl x509 -in revoque.pem -noout -serial | cut -d= -f2)\""

section "5. Profils (pkilint, RFC 5280)"
pip show pkilint 2>/dev/null | grep -i '^version' >> details.log
for c in racine ac-signatures ac-infrastructure tsa ocsp-infrastructure ocsp-signatures cachet; do
  verdict "pkilint RFC 5280 : $c sans erreur" bash -c "lint_pkix_cert lint -s ERROR $c.pem 2>&1 | tee -a pkilint.txt; [ \${PIPESTATUS[0]} = 0 ]"
done
for ac in racine ac-signatures ac-infrastructure; do openssl crl -inform DER -in $ac.crl -out $ac-crl.pem; done
verdict "pkilint CRL ac-signatures sans erreur" bash -c "lint_crl lint -s ERROR -t CRL -p PKIX ac-signatures-crl.pem 2>&1 | tee -a pkilint.txt; [ \${PIPESTATUS[0]} = 0 ]"
verdict "pkilint réponse OCSP sans erreur" bash -c "lint_ocsp_response lint -s ERROR ocsp-bon.der 2>&1 | tee -a pkilint.txt; [ \${PIPESTATUS[0]} = 0 ]"

section "6. pyHanko : PAdES signé, horodaté par la TSA Vina, validé contre la seule racine Vina"
python3 /spike/pdf_essai.py document.pdf
pyhanko sign addsig --field Signature1 --use-pades --timestamp-url "$BASE/tsa" \
  pemder --key cachet-cle.pem --cert cachet.pem --chain ac-signatures.pem --no-pass document.pdf document-signe.pdf >> details.log 2>&1
verdict "pyHanko : signature et horodatage valides (racine Vina seule)" bash -c \
  'pyhanko sign validate --pretty-print --trust racine.pem --other-certs ac-signatures.pem --other-certs ac-infrastructure.pem document-signe.pdf 2>&1 | tee pyhanko.txt; grep -qi "The signature is judged VALID" pyhanko.txt && grep -qi "timestamp token" pyhanko.txt'

section "7. Charge"
rss_avant=$(ps -o rss= -p "$pid")
java -jar /spike/spike-icp.jar charge "$BASE/tsa" "$S" "${CHARGE_REQUETES:-5000}" "${CHARGE_CONCURRENCE:-32}" 50 20 | tee -a details.log
rss_apres=$(ps -o rss= -p "$pid")
echo "{\"rss_ko_au_repos\":$rss_avant,\"rss_ko_apres_charge\":$rss_apres,\"processeurs\":$(nproc)}" > memoire.json
verdict "p95 à 50 requêtes/s < 300 ms, aucune erreur, séries uniques" python3 - <<'EOF'
import json
m = {x["mesure"]: x for x in json.load(open("charge.json"))}
d = m["debit-50-par-s"]
print(m)
assert d["p95_ms"] < 300 and d["erreurs"] == 0 and all(x["series_uniques"] and x["erreurs"] == 0 for x in m.values())
EOF

kill "$pid" 2>/dev/null
echo -e "\n$(grep -c '^OK' "$RES") contrôles réussis, $echecs en échec" | tee -a "$RES"
exit $(( echecs > 0 ))
