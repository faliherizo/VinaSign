#!/usr/bin/env bash
# Inscription du module contractuel (CLM) d'Investissement Québec comme application cliente de VinaSign (idempotent).
#
#   ./application-clm-iq.sh <jwks.json>
#
# Crée l'organisation « Investissement Québec — démonstration CLM » si elle manque, puis y enregistre l'application
# « Module contractuel — Investissement Québec » (production, portées empreintes-signer et horodatage) avec la JWKS
# publique reçue. Rend l'identifiant client à reporter dans VINASIGN_CLIENT_ID du CLM. Relancé, il ne crée rien et rend
# le même identifiant.
#
# Pourquoi un script d'exploitation plutôt que POST /api/v1/applications : l'API exige un administrateur de
# l'organisation authentifié avec MFA, et l'organisation de démonstration d'IQ n'a pas d'administrateur humain. Le
# script reproduit ce que fait EnregistrerApplication : application, empreinte RFC 7638 de chaque clé (une clé n'appartient
# qu'à une application) et événement « application-enregistree » au journal d'audit, l'acteur étant l'exploitation.
# Seule la clé PUBLIQUE passe ici ; la clé privée reste du côté du CLM.
set -euo pipefail
ICI="$(cd "$(dirname "$0")" && pwd)"
JWKS_FICHIER="${1:?usage : $0 <jwks.json>}"
valeur() { grep -E "^$1=" "$ICI/.env.vinasign" | cut -d= -f2-; }
sql() { docker exec -i vinasign-db psql -qtA -v ON_ERROR_STOP=1 -U "$(valeur VINASIGN_DB_UTILISATEUR)" -d vinasign; }
litteral() { printf "'%s'" "${1//\'/\'\'}"; }

ORG_NOM="Investissement Québec — démonstration CLM"
APP_NOM="Module contractuel — Investissement Québec"
ACTEUR="exploitation:application-clm-iq.sh"

# JWKS publique seulement : une clé privée (« d ») ne doit jamais être enregistrée.
jq -e '.keys | length > 0 and all(.kty == "RSA" and .n and .e and (has("d") | not))' "$JWKS_FICHIER" >/dev/null \
  || { echo "❌ JWKS attendue : clés RSA publiques seulement" >&2; exit 1; }
JWKS="$(jq -c . "$JWKS_FICHIER")"

ORG="$(printf "SELECT id FROM organisation WHERE nom = %s;\n" "$(litteral "$ORG_NOM")" | sql)"
if [ -z "$ORG" ]; then
  PLAN="$(printf "SELECT v.code FROM referentiel_valeur v JOIN referentiel_type t ON t.id = v.type_id WHERE t.code = 'plan' AND v.tenant_id IS NULL ORDER BY v.ordre LIMIT 1;\n" | sql)"
  ORG="$(printf "INSERT INTO organisation (id, nom, statut, plan, cree_le, modifie_le) VALUES (gen_random_uuid(), %s, 'active', %s, now(), now()) RETURNING id;\n" \
    "$(litteral "$ORG_NOM")" "$(litteral "$PLAN")" | sql)"
  echo "✓ organisation créée : $ORG_NOM" >&2
fi

CLIENT="$(printf "SELECT client_id FROM application_cliente WHERE tenant_id = '%s' AND nom = %s AND statut = 'active';\n" "$ORG" "$(litteral "$APP_NOM")" | sql)"
if [ -z "$CLIENT" ]; then
  # Même forme que GenerateurIdentifiantClientAleatoire : « vs- » suivi de 128 bits aléatoires en base64url.
  CLIENT="vs-$(openssl rand 16 | base64 | tr '+/' '-_' | tr -d '=\n')"
  EMPREINTES="$(jq -r '.keys[] | {e, kty, n} | tojson' "$JWKS_FICHIER" \
    | while read -r jwk; do printf '%s' "$jwk" | openssl dgst -sha256 -binary | base64 | tr '+/' '-_' | tr -d '=\n'; echo; done)"
  {
    echo "BEGIN;"
    printf "INSERT INTO application_cliente (id, tenant_id, client_id, nom, environnement, jwks, portees, origines_integration) VALUES (gen_random_uuid(), '%s', '%s', %s, 'production', %s::jsonb, ARRAY['empreintes-signer','horodatage'], '{}');\n" \
      "$ORG" "$CLIENT" "$(litteral "$APP_NOM")" "$(litteral "$JWKS")"
    while read -r e; do [ -n "$e" ] && printf "INSERT INTO empreinte_cle_application (empreinte, client_id) VALUES ('%s', '%s');\n" "$e" "$CLIENT"; done <<< "$EMPREINTES"
    printf "INSERT INTO journal_audit (id, tenant_id, acteur, action, cible, survenu_le) VALUES (gen_random_uuid(), '%s', '%s', 'application-enregistree', '%s', now());\n" \
      "$ORG" "$ACTEUR" "$CLIENT"
    echo "COMMIT;"
  } | sql
  echo "✓ application enregistrée : $APP_NOM" >&2
fi
echo "$CLIENT"
