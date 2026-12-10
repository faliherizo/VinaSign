#!/usr/bin/env bash
# Sous-domaines de marque du signataire (VS-123, VS-ADR-015) : certificat joker *.signer.vinasign.vinaitsolution.com.
#
#   deploy/ovh/certificat-sous-domaines.sh emettre      # émet le joker par DNS-01, ajoute le bloc nginx, planifie le
#                                                       # renouvellement, active VINASIGN_SIGNATAIRE_URL_SOUS_DOMAINE
#   deploy/ovh/certificat-sous-domaines.sh renouveler   # appelé par cron : renouvelle à moins de 30 jours, recharge nginx
#
# Prérequis : secrets/ovh-dns.ini (mode 600, hors dépôt), jeton de l'API OVH limité à la zone vinaitsolution.com
# (procédure : docs/exploitation/actions-restantes-ovh.md).
#
# Pourquoi une image et un dossier à part : vina_certbot (image certbot/certbot) n'a pas le greffon dns-ovh, et sa boucle
# « certbot renew » échouerait toutes les 12 h sur une lignée DNS-01 rangée dans /etc/letsencrypt/renewal. La lignée vit
# donc sous /etc/letsencrypt/dns-ovh : nginx la lit par le même montage, vina_certbot ne la voit pas.
set -euo pipefail
ICI="$(cd "$(dirname "$0")" && pwd)"
JOKER='*.signer.vinasign.vinaitsolution.com'
LIGNEE=signer-sous-domaines.vinasign.vinaitsolution.com
MODELE_URL='https://{sous-domaine}.signer.vinasign.vinaitsolution.com'
IMAGE=certbot/dns-ovh:v5.11.0
CERTBOT_CONF="${CERTBOT_CONF:-$HOME/vina-cms/certbot/conf}"
NGINX_CONF="${NGINX_CONF:-$HOME/vina-cms/nginx/prod.conf}"
NGINX_CONTENEUR="${NGINX_CONTENEUR:-vina_nginx}"
IDENTIFIANTS="${OVH_IDENTIFIANTS:-$ICI/secrets/ovh-dns.ini}"
ENV_FICHIER="${ENV_FICHIER:-$ICI/.env.vinasign}"
JOURNAL="${JOURNAL:-$HOME/vina-cms/logs/certificat-sous-domaines.log}"

verifier_identifiants() {
  [ -f "$IDENTIFIANTS" ] || { echo "❌ $IDENTIFIANTS absent — voir docs/exploitation/actions-restantes-ovh.md"; exit 2; }
  # certbot lit ce fichier en root dans le conteneur : lisible par le seul propriétaire sur l'hôte.
  [ -z "$(find "$IDENTIFIANTS" -perm /077)" ] || { echo "❌ $IDENTIFIANTS doit être en mode 600"; exit 2; }
}

certbot_dns() {
  docker run --rm -v "$CERTBOT_CONF:/etc/letsencrypt" -v "$IDENTIFIANTS:/ovh.ini:ro" "$IMAGE" \
    --config-dir /etc/letsencrypt/dns-ovh --work-dir /tmp/certbot --logs-dir /etc/letsencrypt/dns-ovh/journal "$@"
}

obtenir() {
  # Le délai de propagation couvre les serveurs anycast d'OVH ; 60 s ne suffit pas toujours.
  certbot_dns certonly --non-interactive --agree-tos --register-unsafely-without-email --keep-until-expiring \
    --dns-ovh --dns-ovh-credentials /ovh.ini --dns-ovh-propagation-seconds 120 \
    --cert-name "$LIGNEE" -d "$JOKER"
}

bloc_nginx() {
  cat <<EOF

# Sous-domaines de marque du signataire (VS-123, VS-ADR-015) : même écran que signer.vinasign ; le joker le plus long
# l'emporte sur *.vinasign.vinaitsolution.com du portail. Certificat DNS-01 : deploy/ovh/certificat-sous-domaines.sh.
server {
    listen 443 ssl;
    http2 on;
    server_name $JOKER;
    server_tokens off;
    ssl_certificate     /etc/letsencrypt/dns-ovh/live/$LIGNEE/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/dns-ovh/live/$LIGNEE/privkey.pem;
    ssl_protocols       TLSv1.2 TLSv1.3;
    ssl_ciphers         HIGH:!aNULL:!MD5;
    client_max_body_size 2m;
    set \$vinasign_signataire http://vinasign-signataire:8080;
    location / {
        proxy_pass \$vinasign_signataire;
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
    }
}
EOF
}

ajouter_bloc() {
  if grep -qF "server_name $JOKER;" "$NGINX_CONF"; then echo "✓ bloc nginx déjà présent"; return 0; fi
  local copie
  copie="$NGINX_CONF.avant-signer-joker-$(date +%Y%m%d-%H%M%S)"
  cp -p "$NGINX_CONF" "$copie"
  # Ajout en fin de fichier : le fichier est monté seul dans le conteneur, son inode doit rester le même.
  bloc_nginx >> "$NGINX_CONF"
  if docker exec "$NGINX_CONTENEUR" nginx -t >/dev/null 2>&1; then
    docker exec "$NGINX_CONTENEUR" nginx -s reload
    echo "✓ bloc nginx ajouté (copie : $copie)"
  else
    docker exec "$NGINX_CONTENEUR" nginx -t 2>&1 | tail -3 || true
    cat "$copie" > "$NGINX_CONF"
    echo "❌ nginx -t refuse le bloc : configuration restaurée"; return 1
  fi
}

planifier() {
  local ligne="23 4 * * 1 $ICI/certificat-sous-domaines.sh renouveler >> $JOURNAL 2>&1"
  { crontab -l 2>/dev/null | grep -vF "certificat-sous-domaines.sh renouveler" || true; echo "$ligne"; } | crontab -
  echo "✓ renouvellement planifié le lundi à 4 h 23"
}

activer() {
  if grep -qE "^VINASIGN_SIGNATAIRE_URL_SOUS_DOMAINE=.+" "$ENV_FICHIER"; then echo "✓ sous-domaines déjà activés"; return 0; fi
  local tmp
  tmp="$(mktemp)"
  { grep -vE "^VINASIGN_SIGNATAIRE_URL_SOUS_DOMAINE=" "$ENV_FICHIER" || true
    echo "VINASIGN_SIGNATAIRE_URL_SOUS_DOMAINE=$MODELE_URL"; } > "$tmp"
  # cat plutôt que mv : le fichier garde son mode 600 et son propriétaire.
  cat "$tmp" > "$ENV_FICHIER"; rm -f "$tmp"
  echo "✓ VINASIGN_SIGNATAIRE_URL_SOUS_DOMAINE=$MODELE_URL — redémarrage de la version courante"
  "$ICI/deployer.sh" "$(cat "$ICI/.version-courante")"
}

principal() {
  case "${1:-}" in
    emettre) verifier_identifiants; obtenir; ajouter_bloc; planifier; activer ;;
    renouveler) verifier_identifiants; certbot_dns renew --non-interactive --quiet; docker exec "$NGINX_CONTENEUR" nginx -s reload ;;
    *) sed -n '2,6p' "$0"; exit 2 ;;
  esac
}

# Chargé par « source » (essai), le script n'exécute rien.
if [ "${BASH_SOURCE[0]:-}" = "$0" ]; then principal "$@"; fi
