#!/usr/bin/env bash
# Base propre aux services de confiance (VS-ADR-010) dans le PostgreSQL de la démonstration : rôle, base et schéma
# « confiance ». Idempotent, appelé par deployer.sh une fois PostgreSQL démarré. Le mot de passe est tiré au hasard au
# premier passage dans secrets/ (600), et non dans .env.vinasign, que le serveur de la plateforme reçoit en entier.
set -euo pipefail
cd "$(dirname "$0")/.."
FICHIER=secrets/confiance-bd.mdp
[ -s "$FICHIER" ] || (umask 077; openssl rand -hex 24 > "$FICHIER")
MDP="$(cat "$FICHIER")"; [[ "$MDP" =~ ^[0-9a-f]{48}$ ]] || { echo "❌ $FICHIER illisible"; exit 1; }
ADMIN="$(grep -E '^VINASIGN_DB_UTILISATEUR=' .env.vinasign | cut -d= -f2-)"
sql() { docker exec -i vinasign-db psql -qtA -v ON_ERROR_STOP=1 -U "$ADMIN" -d "$1"; }
sql postgres <<EOF
SET client_min_messages = warning;
SELECT 'CREATE ROLE confiance LOGIN' WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'confiance') \gexec
ALTER ROLE confiance PASSWORD '$MDP';
SELECT 'CREATE DATABASE confiance OWNER confiance' WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'confiance') \gexec
REVOKE CONNECT ON DATABASE confiance FROM PUBLIC;
EOF
sql confiance <<< 'SET client_min_messages = warning; CREATE SCHEMA IF NOT EXISTS confiance AUTHORIZATION confiance;'
echo "✓ base des services de confiance prête"
