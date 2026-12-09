#!/usr/bin/env bash
# Validation conforme (VS-192) : corpus produit par le serveur, validé par VinaSign et par l'oracle EU DSS, puis comparé.
set -euo pipefail
ici="$(cd "$(dirname "$0")" && pwd)"
serveur="$ici/../../serveur"
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}"
(cd "$serveur" && mvn -q test -Dtest='PadesLtaTest#le_corpus_de_validation_est_ecrit_pour_l_oracle' -Djacoco.skip=true)
(cd "$ici" && mvn -q compile exec:java -Dexec.mainClass=ca.vinaitsolution.vinasign.oracle.OracleDss -Dexec.args="$serveur/target/corpus-validation" > /dev/null)
node "$ici/comparer.mjs" "$serveur/target/corpus-validation"
