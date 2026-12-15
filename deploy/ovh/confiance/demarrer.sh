#!/bin/sh
# Démarre VinaSign Time (démonstration). Au premier lancement, crée dans le volume /etat : jeton SoftHSM2, autorité de
# démonstration, certificat d'horodatage et matériel mTLS du connecteur interne. Les clés de signature naissent dans le
# jeton, non extractibles, et n'en sortent pas. Rien n'est écrasé : un volume à moitié créé arrête le service.
# Crée de même, dans /cachet, le cachet électronique de la plateforme (VS-ADR-019), émis par une seconde autorité de
# démonstration. Ajouté après coup à un volume existant, il ne touche pas à ce qui s'y trouve.
#
#   VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE   base des adresses portées par le certificat d'horodatage (liste de révocation et
#                                         certificat de l'autorité) : http://, sans redirection (RFC 5280 § 4.2.1.13)
set -eu
ETAT=/etat
ICI=/opt/demonstration
export SOFTHSM2_CONF="$ETAT/softhsm2.conf"
umask 077

module() { # <nom> : configuration SunPKCS11 du jeton
  cat > "$ETAT/pkcs11-$1.cfg" <<EOF
name = vinasign-$1
library = /usr/lib/softhsm/libsofthsm2.so
slot = $EMPLACEMENT
# SoftHSM2 ne sait pas signer en plusieurs parties avec ce mécanisme : le JDK calcule le condensat et signe par CKM_ECDSA.
disabledMechanisms = {
  CKM_ECDSA_SHA256
}
attributes(generate, CKO_PRIVATE_KEY, *) = {
  CKA_TOKEN = true
  CKA_PRIVATE = true
  CKA_SENSITIVE = true
  CKA_EXTRACTABLE = false
}
EOF
}
generer() { # <étiquette> <sujet> <jours> <extensions…>
  etiquette="$1"; sujet="$2"; jours="$3"; shift 3
  keytool -genkeypair -keystore NONE -storetype PKCS11 -addprovider SunPKCS11 -providerarg "$ETAT/pkcs11-autorite.cfg" \
    -storepass:file "$ETAT/pin" -alias "$etiquette" -dname "$sujet" -validity "$jours" \
    -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA "$@"
}
exporter() { # <étiquette>
  keytool -exportcert -rfc -keystore NONE -storetype PKCS11 -addprovider SunPKCS11 -providerarg "$ETAT/pkcs11-autorite.cfg" \
    -storepass:file "$ETAT/pin" -alias "$1"
}
feuille_mtls() { # <fichier> <nom> <usage étendu>
  openssl req -new -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -subj "/CN=$2" \
    -keyout "$ETAT/$1-cle.pem" -out /tmp/demande.csr 2>/dev/null
  printf 'keyUsage=critical,digitalSignature\nextendedKeyUsage=%s\nsubjectAltName=DNS:%s\n' "$3" "$2" > /tmp/extensions.cnf
  openssl x509 -req -in /tmp/demande.csr -CA "$ETAT/ac-mtls.pem" -CAkey /tmp/ac-mtls-cle.pem -days 1095 \
    -extfile /tmp/extensions.cnf -out "$ETAT/$1.pem" 2>/dev/null
}
initialiser() {
  ADRESSE="${VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE:?adresse publique attendue}"
  printf 'directories.tokendir = %s/jetons\nobjectstore.backend = file\nlog.level = ERROR\n' "$ETAT" > "$SOFTHSM2_CONF"
  mkdir "$ETAT/jetons"
  openssl rand -hex 16 > "$ETAT/pin"; openssl rand -hex 16 > "$ETAT/so-pin"
  softhsm2-util --init-token --free --label vinasign-time --pin "$(cat "$ETAT/pin")" --so-pin "$(cat "$ETAT/so-pin")" > /dev/null
  EMPLACEMENT="$(softhsm2-util --show-slots | awk '/^Slot [0-9]+/{s=$2} /Label: *vinasign-time/{print s; exit}')"
  [ -n "$EMPLACEMENT" ] || { echo "❌ jeton SoftHSM2 introuvable"; exit 1; }
  module autorite; module horodatage

  O="O=Vina IT Solution,C=CA"
  generer ac-1 "CN=Autorité VinaSign Time (démonstration),$O" 7300 \
    -ext bc:critical=ca:true,pathlen:0 -ext ku:critical=keyCertSign,cRLSign
  generer tsa-1 "CN=VinaSign Time (démonstration),$O" 1095 -signer ac-1 \
    -ext ku:critical=digitalSignature -ext eku:critical=timeStamping \
    -ext "crl=uri:$ADRESSE/crl/vinasign-time.crl" -ext "aia=caIssuers:uri:$ADRESSE/ac/vinasign-time.cer"
  exporter ac-1 > "$ETAT/ac.pem"
  { exporter tsa-1; cat "$ETAT/ac.pem"; } > "$ETAT/tsa-chaine.pem"

  # Lien interne (mTLS) : sa petite autorité ne sert qu'ici, sa clé disparaît avec /tmp.
  openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 1095 -subj "/CN=mTLS VinaSign demonstration" \
    -keyout /tmp/ac-mtls-cle.pem -out "$ETAT/ac-mtls.pem" 2>/dev/null
  feuille_mtls serveur vinasign-confiance serverAuth
  feuille_mtls client plateforme-demonstration clientAuth
  rm -f /tmp/ac-mtls-cle.pem /tmp/demande.csr /tmp/extensions.cnf
  touch "$ETAT/pret"
  echo "✓ autorité de démonstration créée"
}

if [ ! -f "$ETAT/pret" ]; then
  [ -z "$(ls -A "$ETAT")" ] || { echo "❌ /etat est incomplet : rien n'est écrasé. Examiner le volume avant de relancer."; exit 1; }
  initialiser
fi
# Cachet de la plateforme. Sa clé est un fichier PKCS#12 que le serveur lit par un volume : démonstration seulement, le serveur
# refuse ce format en production.
creer_cachet() {
  ADRESSE="${VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE:?adresse publique attendue}"
  O="O=Vina IT Solution,C=CA"
  generer ac-signatures "CN=Autorité Vina Signatures (démonstration),$O" 7300 \
    -ext bc:critical=ca:true,pathlen:0 -ext ku:critical=keyCertSign,cRLSign
  exporter ac-signatures > "$ETAT/ac-signatures.pem"
  openssl req -new -newkey rsa:3072 -nodes -subj "/CN=demande" -keyout /tmp/cachet.key -out /tmp/cachet.csr 2>/dev/null
  keytool -gencert -rfc -keystore NONE -storetype PKCS11 -addprovider SunPKCS11 -providerarg "$ETAT/pkcs11-autorite.cfg" \
    -storepass:file "$ETAT/pin" -alias ac-signatures -infile /tmp/cachet.csr -validity 1095 -sigalg SHA256withECDSA \
    -dname "CN=Vina IT Solution — cachet VinaSign (démonstration),$O" \
    -ext bc:critical=ca:false -ext ku:critical=digitalSignature,nonRepudiation \
    -ext "crl=uri:$ADRESSE/crl/signatures.crl" -ext "aia=caIssuers:uri:$ADRESSE/ac/signatures.cer" > /tmp/cachet.pem
  openssl rand -hex 24 > "$ETAT/cachet-mot-de-passe"
  openssl pkcs12 -export -name cachet -inkey /tmp/cachet.key -in /tmp/cachet.pem -certfile "$ETAT/ac-signatures.pem" \
    -passout "file:$ETAT/cachet-mot-de-passe" -out /cachet/cachet.p12
  # Le serveur le lit sous un autre compte ; le mot de passe, lui, reste dans /etat.
  chmod 644 /cachet/cachet.p12
  cp /tmp/cachet.pem "$ETAT/cachet.pem"; rm -f /tmp/cachet.key /tmp/cachet.csr /tmp/cachet.pem
  touch "$ETAT/cachet-pret"
  echo "✓ cachet de démonstration créé"
}
if [ ! -f "$ETAT/cachet-pret" ]; then
  [ ! -f "$ETAT/ac-signatures.pem" ] || { echo "❌ cachet incomplet : rien n'est écrasé. Examiner le volume avant de relancer."; exit 1; }
  creer_cachet
fi

VINASIGN_CONFIANCE_TSA_PIN="$(cat "$ETAT/pin")"; VINASIGN_CONFIANCE_AC_PIN="$VINASIGN_CONFIANCE_TSA_PIN"
export VINASIGN_CONFIANCE_TSA_PIN VINASIGN_CONFIANCE_AC_PIN
exec java -XX:MaxRAMPercentage=60 -Djava.io.tmpdir=/tmp org.springframework.boot.loader.launch.JarLauncher \
  "--spring.config.additional-location=file:$ICI/application-demonstration.yml"
