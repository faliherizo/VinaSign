#!/usr/bin/env bash
# Comptes de la démonstration (idempotent). Chaque compte existe à la fois dans la base de VinaSign (rôles du portail) et
# dans Keycloak (identité). Son mot de passe initial, tiré au hasard, est rangé dans secrets/comptes-demo.txt (600) ; il
# est provisoire : à la première connexion, Keycloak fait choisir un mot de passe, puis enrôler un code à usage unique.
#
#   ./comptes-demo.sh                       crée les comptes manquants, sans toucher aux autres
#   ./comptes-demo.sh --reinitialiser       remet TOUS les comptes à l'état de première connexion
#   ./comptes-demo.sh --reinitialiser <courriel>…   seulement ceux-là
#
# Réinitialiser tire un nouveau mot de passe provisoire, retire le code à usage unique enrôlé et lève le verrouillage
# anti-force brute : c'est le seul moyen de rendre un compte de démonstration à une autre personne, puisque le mot de
# passe choisi et le téléphone enrôlé sont les siens. La ligne du compte est remplacée dans comptes-demo.txt.
set -euo pipefail
# Sous pipefail, « commande | grep -q » est faux au hasard : grep -q ferme le tube au premier résultat et la commande
# reçoit SIGPIPE. La sortie est donc lue entière, puis cherchée.
contient() { grep -q -- "$2" <<< "$1"; }
ICI="$(cd "$(dirname "$0")" && pwd)"
SECRETS="$ICI/secrets/comptes-demo.txt"
valeur() { grep -E "^$1=" "$ICI/.env.vinasign" | cut -d= -f2-; }
kc() { docker exec -i vinasign-keycloak /opt/keycloak/bin/kcadm.sh "$@"; }
sql() { docker exec -i vinasign-db psql -qtA -U "$(valeur VINASIGN_DB_UTILISATEUR)" -d vinasign; }

REINITIALISER=non
CIBLES=()
if [ "${1:-}" = --reinitialiser ]; then REINITIALISER=oui; shift; CIBLES=("$@"); fi

# Session d'administration propre au script : celle de kcadm expire, et le script doit pouvoir être lancé seul, hors
# déploiement. Le mot de passe passe par l'environnement du conteneur, jamais par la ligne de commande.
docker exec -e KC_MDP="$(valeur KEYCLOAK_ADMIN_MDP)" vinasign-keycloak sh -c \
  '/opt/keycloak/bin/kcadm.sh config credentials --server http://localhost:8080 --realm master --user "'"$(valeur KEYCLOAK_ADMIN)"'" --password "$KC_MDP"' \
  >/dev/null

identifiant() { kc get users -r vinasign -q exact=true -q email="$1" --fields id | grep -o '[0-9a-f-]\{36\}' || true; }

# Nouveau mot de passe provisoire, rangé dans comptes-demo.txt à la place de l'ancienne ligne du compte.
provisoire() { # $1 courriel, $2 libellé complet
  local m; m="$(openssl rand -base64 24 | tr -d '\n/+=' | cut -c1-20)"
  docker exec -e MDP="$m" vinasign-keycloak sh -c '/opt/keycloak/bin/kcadm.sh set-password -r vinasign --username '"$1"' --new-password "$MDP" --temporary' >/dev/null
  ( umask 077; touch "$SECRETS"
    grep -v -F " : $1 / " "$SECRETS" > "$SECRETS.tmp" || true
    printf '%s : %s / %s (provisoire)\n' "$2" "$1" "$m" >> "$SECRETS.tmp"
    mv "$SECRETS.tmp" "$SECRETS" )
}

vise() { [ "${#CIBLES[@]}" -eq 0 ] && return 0; local c; for c in "${CIBLES[@]}"; do [ "$c" = "$1" ] && return 0; done; return 1; }

reinitialiser() { # $1 courriel, $2 libellé complet
  local id cred; id="$(identifiant "$1")"
  [ -n "$id" ] || { echo "❌ $1 absent de Keycloak"; return 1; }
  for cred in $(kc get "users/$id/credentials" -r vinasign | tr -d '\n ' | grep -o '"id":"[0-9a-f-]\{36\}","type":"otp"' | cut -d'"' -f4); do
    kc delete "users/$id/credentials/$cred" -r vinasign
  done
  kc update "users/$id" -r vinasign -s 'requiredActions=["CONFIGURE_TOTP","UPDATE_PASSWORD"]' -s enabled=true
  kc delete "attack-detection/brute-force/users/$id" -r vinasign
  provisoire "$1" "$2"
  echo "✓ compte réinitialisé : $1 (secrets/comptes-demo.txt)"
}

# Identité Keycloak du compte : créée si elle manque, réinitialisée sur demande, laissée telle quelle sinon.
identite() { # $1 courriel, $2 prénom, $3 nom, $4 libellé complet
  if [ -z "$(identifiant "$1")" ]; then
    kc create users -r vinasign -s username="$1" -s email="$1" -s emailVerified=true -s enabled=true -s firstName="$2" -s lastName="$3" \
      -s 'requiredActions=["CONFIGURE_TOTP"]' >/dev/null
    provisoire "$1" "$4"
    echo "✓ compte créé : $1 (secrets/comptes-demo.txt)"
  elif [ "$REINITIALISER" = oui ] && vise "$1"; then
    reinitialiser "$1" "$4"
  fi
}

# Administrateur de la plateforme, créé par l'exploitation comme le prévoit VS-014 (aucune API ne le crée).
printf "INSERT INTO utilisateur_portail (id, courriel, roles) SELECT gen_random_uuid(), '%s', ARRAY['administrateur-plateforme']
        WHERE NOT EXISTS (SELECT 1 FROM utilisateur_portail WHERE courriel = '%s');\n" plateforme@vinasign.vinaitsolution.com plateforme@vinasign.vinaitsolution.com | sql
identite plateforme@vinasign.vinaitsolution.com Administration Plateforme \
  "Administrateur de la plateforme (https://vinasign.vinaitsolution.com)"

# Organisation de démonstration, Municipalité de Rivière-Claire : son administratrice et sa préparatrice. Les autres
# utilisateurs d'une organisation se créent par son administrateur.
ORG_NOM="Municipalité de Rivière-Claire (démonstration)"
ORG="$(printf "SELECT id FROM organisation WHERE nom = '%s';\n" "$ORG_NOM" | sql)"
if [ -z "$ORG" ]; then
  PLAN="$(printf "SELECT v.code FROM referentiel_valeur v JOIN referentiel_type t ON t.id = v.type_id WHERE t.code = 'plan' AND v.tenant_id IS NULL ORDER BY v.ordre LIMIT 1;\n" | sql)"
  ORG="$(printf "INSERT INTO organisation (id, nom, statut, plan, cree_le, modifie_le) VALUES (gen_random_uuid(), '%s', 'active', '%s', now(), now()) RETURNING id;\n" "$ORG_NOM" "$PLAN" | sql)"
  # psql -q ne rend que l'identifiant : pas de « head », qui fermerait le tube et ferait échouer le script (pipefail).
  echo "✓ organisation de démonstration créée"
fi
compte() { # $1 courriel, $2 prénom, $3 nom, $4 rôles (tableau SQL), $5 libellé, $6 « plateforme » : sans organisation
  local portee="'$ORG'" ou="Rivière-Claire, démonstration"
  [ "${6:-}" = plateforme ] && portee=NULL && ou="plateforme VinaSign"
  printf "INSERT INTO utilisateur_portail (id, tenant_id, courriel, roles) SELECT gen_random_uuid(), %s, '%s', %s
          WHERE NOT EXISTS (SELECT 1 FROM utilisateur_portail WHERE courriel = '%s');\n" "$portee" "$1" "$4" "$1" | sql
  identite "$1" "$2" "$3" "$5 ($ou)"
}
compte admin@riviere-claire.vinasign.vinaitsolution.com Camille Gagnon "ARRAY['administrateur-organisation']" "Administratrice de l'organisation"
compte preparation@riviere-claire.vinasign.vinaitsolution.com Léa Fortin "ARRAY['preparateur','auditeur']" "Préparatrice"
# Opérateur d'enregistrement de Vina (VS-171, VS-172) : utilisateur de la plateforme, sans organisation ; il décide des
# demandes de cachet d'organisation (écran « Demandes de cachet »). Rôle accordé seulement après le code à usage unique.
compte operateur@vinasign.vinaitsolution.com Alex Tremblay "ARRAY['operateur-enregistrement']" "Opérateur d'enregistrement" plateforme
# Console de la confiance (VS-ADR-016) : deux officiers de sécurité, pour montrer la règle des deux personnes, et un
# auditeur interne (journal en lecture). Console ouverte par tunnel SSH seulement (127.0.0.1:8302).
compte officier-a@vinasign.vinaitsolution.com Mia Roy "ARRAY['officier-securite']" "Officière de sécurité A" plateforme
compte officier-b@vinasign.vinaitsolution.com Noah Côté "ARRAY['officier-securite']" "Officier de sécurité B" plateforme
compte auditeur@vinasign.vinaitsolution.com Lou Bélanger "ARRAY['auditeur-interne']" "Auditeur interne" plateforme
