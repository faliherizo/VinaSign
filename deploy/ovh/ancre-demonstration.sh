#!/usr/bin/env bash
# Met une autorité de démonstration sur la liste de confiance de la plateforme, ou l'en retire (idempotent) : celle des
# cachets (vinasign-icp, par défaut) ou celle de VinaSign Time (vinasign-confiance, VS-163).
#
#   ./ancre-demonstration.sh             ajoute l'ancre si elle n'est pas en vigueur
#   ./ancre-demonstration.sh --retirer   la retire, par exemple à la mise en service de l'ICP Vina (VS-163)
#   ./ancre-demonstration.sh --vinasign-time [--retirer]   même chose pour l'autorité de VinaSign Time
#   ./ancre-demonstration.sh --cachet-vina [--retirer]     même chose pour celle du cachet Vina (VS-ADR-019)
#
# Effet : /verifier déclare valides, pour tout visiteur, les documents scellés par cette plateforme, y compris ceux des
# applications clientes. Leurs certificats portent « bac à sable » ou « démonstration » : « valide » ne dit rien de plus que « scellé ici ».
#
# La voie normale est l'écran « Liste de confiance » du portail (administrateur de la plateforme, MFA). Ce script sert à
# l'exploitation, qui tient déjà le serveur et la clé de cette autorité. Il reproduit ce que fait ModifierListeDeConfiance :
# la version suivante de l'historique, avec un motif du référentiel ; l'acteur consigné est l'exploitation, jamais une personne.
set -euo pipefail
ICI="$(cd "$(dirname "$0")" && pwd)"
valeur() { grep -E "^$1=" "$ICI/.env.vinasign" | cut -d= -f2-; }
sql() { docker exec -i vinasign-db psql -qtA -v ON_ERROR_STOP=1 -U "$(valeur VINASIGN_DB_UTILISATEUR)" -d vinasign; }
litteral() { printf "'%s'" "${1//\'/\'\'}"; }

if [ "${1:-}" = --vinasign-time ]; then
  shift
  certificat() { docker exec vinasign-confiance cat /etat/ac.pem; }
  PUBLIEE="${VINASIGN_AC_PUBLIEE:-$(valeur VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE)/ac/vinasign-time.cer}"
elif [ "${1:-}" = --cachet-vina ]; then
  shift
  certificat() { docker exec vinasign-confiance cat /etat/ac-signatures.pem; }
  PUBLIEE="${VINASIGN_AC_PUBLIEE:-$(valeur VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE)/ac/signatures.cer}"
else
  certificat() { docker exec vinasign-icp cat /etat/ac/ac.pem; }
  PUBLIEE="${VINASIGN_AC_PUBLIEE:-https://vinasign.vinaitsolution.com/icp/ac.cer}"
fi
ACTEUR="exploitation:ancre-demonstration.sh"
case "${1:-}" in
  "") OPERATION=ajout; MOTIF=nouvelle-ac ;;
  --retirer) OPERATION=retrait; MOTIF=fin-de-vie ;;
  *) echo "usage : $0 [--vinasign-time|--cachet-vina] [--retirer]" >&2; exit 2 ;;
esac

PEM="$(certificat)"
x509() { openssl x509 -noout "$@" <<< "$PEM"; }
EMPREINTE="$(openssl x509 -outform DER <<< "$PEM" | openssl dgst -sha256 -r | cut -d' ' -f1)"
[[ "$EMPREINTE" =~ ^[0-9a-f]{64}$ ]] || { echo "❌ empreinte illisible" >&2; exit 1; }

DERNIERE="$(printf "SELECT operation FROM liste_confiance_modification WHERE empreinte = '%s' ORDER BY version DESC LIMIT 1;\n" "$EMPREINTE" | sql)"
if [ "${DERNIERE:-retrait}" = "$OPERATION" ]; then
  echo "✓ rien à faire ($OPERATION déjà en vigueur) : $EMPREINTE"; exit 0
fi

if [ "$OPERATION" = ajout ]; then
  # Le certificat que les vérificateurs externes téléchargent doit être celui de l'autorité qui scelle réellement.
  EMPREINTE_PUBLIEE="$(curl -fsS "$PUBLIEE" | openssl dgst -sha256 -r | cut -d' ' -f1)"
  [ "$EMPREINTE_PUBLIEE" = "$EMPREINTE" ] || { echo "❌ le certificat publié n'est pas celui de l'autorité : rien n'est ajouté" >&2; exit 1; }
fi

MOTIF_VALIDE="$(printf "SELECT count(*) FROM referentiel_valeur v JOIN referentiel_type t ON t.id = v.type_id WHERE t.code = 'motif-liste-confiance' AND v.tenant_id IS NULL AND v.actif AND v.code = '%s' AND v.attributs ->> 'operation' = '%s';\n" "$MOTIF" "$OPERATION" | sql)"
[ "$MOTIF_VALIDE" = 1 ] || { echo "❌ motif « $MOTIF » absent du référentiel pour l'opération « $OPERATION »" >&2; exit 1; }

# Sujet sous la forme RFC 2253 que rend X500Principal.getName(), comme une ancre ajoutée à l'écran.
SUJET="$(x509 -subject -nameopt RFC2253,-esc_msb,utf8 | sed 's/^subject= *//')"
FIN="$(x509 -enddate | cut -d= -f2)"
DER_HEX="$(openssl x509 -outform DER <<< "$PEM" | od -An -v -tx1 | tr -d ' \n')"
{
  echo "BEGIN;"
  printf "INSERT INTO ancre_confiance (empreinte, sujet, fin, certificat) VALUES ('%s', %s, '%s'::timestamptz, decode('%s', 'hex')) ON CONFLICT (empreinte) DO NOTHING;\n" \
    "$EMPREINTE" "$(litteral "$SUJET")" "$FIN" "$DER_HEX"
  printf "INSERT INTO liste_confiance_modification (version, operation, empreinte, motif, acteur, le) SELECT coalesce(max(version), 0) + 1, '%s', '%s', '%s', '%s', now() FROM liste_confiance_modification;\n" \
    "$OPERATION" "$EMPREINTE" "$MOTIF" "$ACTEUR"
  echo "COMMIT;"
} | sql
echo "✓ $OPERATION consigné (motif $MOTIF) : $SUJET — $EMPREINTE"
