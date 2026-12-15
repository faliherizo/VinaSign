#!/usr/bin/env bash
# Déploie une version de VinaSign sur le VPS — appelé par .github/workflows/deployer-vinasign.yml, ou à la main.
#
#   deploy/ovh/deployer.sh <version>          # images vinasign/{serveur,web-portail,web-signataire,web-confiance,icp}:<version> chargées,
#                                             et confiance-demonstration si VINASIGN_CONFIANCE_ACTIF=true
#   deploy/ovh/deployer.sh --retour-arriere   # revient à la version précédente, base comprise
#
# 1. sauvegarde la base (pg_dump) — ~/sauvegardes/vinasign, les 10 dernières ;
# 2. démarre l'ICP, lit le mot de passe du magasin de cachet dans son volume et la clé des jetons dans secrets/ : ils ne
#    passent que par l'environnement du processus compose, jamais par un fichier ni par la ligne de commande ;
# 3. démarre la version (Liquibase applique ses migrations), attend la santé du serveur et des deux interfaces ;
# 4. configure Keycloak (idempotent) et crée l'administrateur de la plateforme s'il manque ;
# 5. en cas d'échec : restaure la base, redémarre la version précédente, sort en erreur.
set -euo pipefail
ICI="$(cd "$(dirname "$0")" && pwd)"
cd "$ICI"
SAUVEGARDES="$HOME/sauvegardes/vinasign"
DELAI_SANTE_S=420
[ -f .env.vinasign ] || { echo "❌ deploy/ovh/.env.vinasign absent — lancer deploy/ovh/preparer-serveur.sh"; exit 2; }
[ -f secrets/jetons.pem ] || { echo "❌ secrets/jetons.pem absent — lancer deploy/ovh/preparer-serveur.sh"; exit 2; }
# Médias de la vitrine : le dossier existe toujours (vide tant que la vidéo n'est pas publiée : la vitrine le dit alors).
mkdir -p medias
PRECEDENTE="$(cat .version-courante 2>/dev/null || true)"
if [ "${1:-}" = "--retour-arriere" ]; then
  VERSION="$(cat .version-precedente 2>/dev/null || true)"; [ -n "$VERSION" ] || { echo "❌ aucune version précédente"; exit 2; }
else
  VERSION="${1:?version attendue (sha court)}"
fi
valeur() { grep -E "^$1=" .env.vinasign | cut -d= -f2-; }
UTILISATEUR_BASE="$(valeur VINASIGN_DB_UTILISATEUR)"
# Cachet : autorité « bac à sable » (pkcs12, par défaut), autorité Vina de démonstration (vina, VS-ADR-019) ou certificat externe dans Azure Key Vault (VS-ADR-017).
FICHIERS=(-f docker-compose.yml); CACHET_CHAINE=""; SECRET_AZURE=""
CACHET="$(valeur VINASIGN_CACHET_FOURNISSEUR || true)"
case "${CACHET:-pkcs12}" in
  pkcs12) ;;
  vina) [ "$(valeur VINASIGN_CONFIANCE_ACTIF || true)" = true ] || { echo "❌ le cachet Vina exige VINASIGN_CONFIANCE_ACTIF=true"; exit 2; } ;;
  key-vault)
    for f in secrets/cachet-chaine.pem secrets/azure-client-secret; do
      [ -s "$f" ] || { echo "❌ deploy/ovh/$f absent — voir docs/exploitation/cachet-externe.md"; exit 2; }
    done
    FICHIERS+=(-f docker-compose.key-vault.yml)
    CACHET_CHAINE="$(cat secrets/cachet-chaine.pem)"; SECRET_AZURE="$(cat secrets/azure-client-secret)" ;;
  *) echo "❌ VINASIGN_CACHET_FOURNISSEUR inconnu : $CACHET (pkcs12, vina ou key-vault)"; exit 2 ;;
esac
IMAGES=(serveur web-portail web-signataire web-confiance icp)
CONFIANCE="$(valeur VINASIGN_CONFIANCE_ACTIF || true)"
[ "$CONFIANCE" != true ] || IMAGES+=(confiance-demonstration)
# VinaSign Time (VS-163) : absent des versions antérieures à son image. Un retour arrière vers l'une d'elles s'en passe, et
# la plateforme horodate alors par l'autorité suivante de VINASIGN_HORODATAGE_URL.
avec_confiance() { [ "$CONFIANCE" = true ] && docker image inspect "vinasign/confiance-demonstration:$1" >/dev/null 2>&1; }
composer() {
  local fichiers=("${FICHIERS[@]}") mdp=""
  if [ -s secrets/confiance-bd.mdp ] && avec_confiance "$1"; then
    fichiers+=(-f docker-compose.confiance.yml); mdp="$(cat secrets/confiance-bd.mdp)"
    [ "$CACHET" != vina ] || fichiers+=(-f docker-compose.cachet-vina.yml)
  fi
  VINASIGN_CONFIANCE_DB_MDP="$mdp" VINASIGN_VERSION="$1" VINASIGN_AZURITE_CLE="$(valeur VINASIGN_AZURITE_CLE)" VINASIGN_CACHET_CHAINE="$CACHET_CHAINE" AZURE_CLIENT_SECRET="$SECRET_AZURE" \
    docker compose -p vinasign --env-file .env.vinasign "${fichiers[@]}" "${@:2}"
}
for image in "${IMAGES[@]}"; do
  docker image inspect "vinasign/$image:$VERSION" >/dev/null 2>&1 || { echo "❌ image vinasign/$image:$VERSION absente (docker load)"; exit 2; }
done

ARCHIVE=""
sauvegarder() {
  [ "$(docker inspect -f '{{.State.Running}}' vinasign-db 2>/dev/null)" = "true" ] || return 0
  mkdir -p "$SAUVEGARDES"; chmod 700 "$SAUVEGARDES"
  ARCHIVE="$SAUVEGARDES/vinasign-$(date +%Y%m%d-%H%M%S)-${PRECEDENTE:-initiale}.dump"
  docker exec vinasign-db pg_dump -U "$UTILISATEUR_BASE" -d vinasign -Fc > "$ARCHIVE"; chmod 600 "$ARCHIVE"
  # Base des services de confiance : sauvegardée, jamais restaurée d'office. Son journal est une chaîne de preuve en ajout
  # seul ; revenir en arrière effacerait des opérations réellement faites.
  if [ "$(docker exec vinasign-db psql -qtA -U "$UTILISATEUR_BASE" -d postgres -c "SELECT count(*) FROM pg_database WHERE datname = 'confiance'")" = 1 ]; then
    docker exec vinasign-db pg_dump -U "$UTILISATEUR_BASE" -d confiance -Fc > "$SAUVEGARDES/confiance-$(date +%Y%m%d-%H%M%S).dump"
    chmod 600 "$SAUVEGARDES"/confiance-*.dump
    ls -1t "$SAUVEGARDES"/confiance-*.dump | tail -n +11 | xargs -r rm -f
  fi
  ls -1t "$SAUVEGARDES"/vinasign-*.dump | tail -n +11 | xargs -r rm -f
  echo "✓ sauvegarde : $ARCHIVE ($(du -h "$ARCHIVE" | cut -f1))"
}
restaurer() {
  [ -n "$ARCHIVE" ] || return 0
  echo "↩ restauration de la base : $ARCHIVE"
  docker stop vinasign-serveur >/dev/null 2>&1 || true
  docker exec -i vinasign-db pg_restore -U "$UTILISATEUR_BASE" -d vinasign --clean --if-exists --no-owner < "$ARCHIVE"
}
sain() { [ "$(docker inspect -f '{{.State.Health.Status}}' "$1" 2>/dev/null)" = "healthy" ]; }
en_sante() {
  local fin=$((SECONDS + DELAI_SANTE_S))
  while [ $SECONDS -lt $fin ]; do
    if sain vinasign-serveur && docker exec vinasign-portail wget -qO /dev/null http://127.0.0.1:8080/api/v1/referentiels \
      && docker exec vinasign-signataire wget -qO /dev/null http://127.0.0.1:8080/ \
      && docker exec vinasign-console wget -qO /dev/null http://127.0.0.1:8080/; then return 0; fi
    sleep 5
  done
  return 1
}
demarrer() {
  # Compose interpole tout le fichier, serveur compris : ses deux secrets reçoivent ici une valeur d'attente, sans effet
  # sur les services démarrés dans cette première phase (le serveur n'en fait pas partie).
  VINASIGN_CACHET_MOT_DE_PASSE=attente VINASIGN_JETONS_CLE_PRIVEE=attente composer "$1" up -d base stockage conversion icp courriel keycloak
  local fin=$((SECONDS + 180)); until sain vinasign-icp; do [ $SECONDS -lt $fin ] || { echo "❌ ICP non prête"; return 1; }; sleep 3; done
  if avec_confiance "$1"; then "$ICI/confiance/preparer-base.sh"; fi
  local magasin=(vinasign-icp /etat/mot-de-passe.txt)
  if [ "$CACHET" = vina ] && avec_confiance "$1"; then
    # Le service crée le cachet à son premier démarrage : il précède donc le serveur, encore à l'ancienne version ici.
    VINASIGN_CACHET_MOT_DE_PASSE=attente VINASIGN_JETONS_CLE_PRIVEE=attente composer "$1" up -d horloge confiance
    fin=$((SECONDS + 180)); until sain vinasign-confiance; do [ $SECONDS -lt $fin ] || { echo "❌ services de confiance non prêts"; return 1; }; sleep 3; done
    magasin=(vinasign-confiance /etat/cachet-mot-de-passe)
  fi
  VINASIGN_CACHET_MOT_DE_PASSE="$(docker exec "${magasin[0]}" cat "${magasin[1]}")" \
  VINASIGN_JETONS_CLE_PRIVEE="$(cat secrets/jetons.pem)" composer "$1" up -d --remove-orphans
  relier_interfaces
}
# Le nginx de chaque interface résout l'adresse du serveur à son démarrage seulement. Un déploiement qui ne recrée que le
# serveur (réglage changé, même version) lui donne une autre adresse : sans ce redémarrage, les interfaces répondent 502.
relier_interfaces() {
  local serveur i; serveur="$(docker inspect -f '{{.State.StartedAt}}' vinasign-serveur)"
  for i in vinasign-portail vinasign-signataire vinasign-console; do
    if [[ "$(docker inspect -f '{{.State.StartedAt}}' "$i")" < "$serveur" ]]; then docker restart "$i" >/dev/null; fi
  done
}

echo "▶ déploiement de VinaSign $VERSION (précédente : ${PRECEDENTE:-aucune})"
sauvegarder
demarrer "$VERSION"
if ! en_sante; then
  echo "❌ $VERSION ne répond pas après ${DELAI_SANTE_S} s — journal du serveur :"
  docker logs --tail 80 vinasign-serveur 2>&1 || true
  if [ -n "$PRECEDENTE" ] && [ "$PRECEDENTE" != "$VERSION" ]; then
    restaurer; echo "↩ retour à $PRECEDENTE"; demarrer "$PRECEDENTE"
    en_sante && echo "✓ $PRECEDENTE rétablie" || echo "❌ $PRECEDENTE ne répond pas non plus"
  fi
  exit 1
fi
"$ICI/keycloak/configurer.sh"
"$ICI/comptes-demo.sh"
if [ "$VERSION" != "$PRECEDENTE" ]; then
  [ -n "$PRECEDENTE" ] && echo "$PRECEDENTE" > .version-precedente
  echo "$VERSION" > .version-courante
fi
GARDER="$(cat .version-courante) $(cat .version-precedente 2>/dev/null || true)"
for ref in $(docker images --format '{{.Repository}}:{{.Tag}}' | grep '^vinasign/'); do
  [[ " $GARDER " == *" ${ref##*:} "* ]] || docker rmi "$ref" >/dev/null 2>&1 || true
done
echo "✓ VinaSign $VERSION en service — https://vinasign.vinaitsolution.com"
