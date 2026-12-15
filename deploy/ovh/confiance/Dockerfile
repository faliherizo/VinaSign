# Image de DÉMONSTRATION des services de confiance (VPS OVH, VS-163) : l'image de production, plus un module PKCS#11
# logiciel (SoftHSM2) et le script qui crée l'autorité de démonstration. L'image de production n'en dépend jamais : elle
# reçoit la bibliothèque du HSM par un volume (infra/helm/confiance).
ARG BASE=vinasign/confiance:latest
# hadolint ignore=DL3006
FROM ${BASE}
USER root
# chrony-nts remplace chrony : sous Alpine, chronyd sans ce suffixe est compilé sans NTS et ne retient aucune source
# authentifiée.
RUN apk del --no-cache chrony && apk add --no-cache chrony-nts softhsm openssl \
  && rm -f /etc/chrony/chrony.conf && chronyd --version | grep -q -- '+NTS'
# /etat : jeton, PIN et certificats (volume). /cachet : magasin du cachet, lu par le serveur (volume). /run/chrony : socket partagé avec le conteneur de l'horloge (volume) ; chronyd
# exige que ce dossier lui appartienne et ne soit pas ouvert à tous. Un volume neuf reprend ces droits.
RUN install -d -o 10001 -g 10001 -m 700 /etat && install -d -o 10001 -g 10001 -m 755 /cachet && install -d -o 10001 -g 10001 -m 750 /run/chrony
COPY --chmod=755 demarrer.sh /opt/demonstration/demarrer.sh
COPY --chmod=644 application-demonstration.yml chrony.conf /opt/demonstration/
USER 10001:10001
ENTRYPOINT ["/opt/demonstration/demarrer.sh"]
