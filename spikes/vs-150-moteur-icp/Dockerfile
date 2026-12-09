# Spike VS-150 : TSA, AC, OCSP et CRL sur Bouncy Castle, clés dans SoftHSM2 par PKCS#11, vérifiés par des outils
# indépendants (OpenSSL 3, pkilint, pyHanko). Image d'essai seulement.
FROM maven:3.9-eclipse-temurin-21 AS construction
WORKDIR /spike
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update \
    && apt-get install -y --no-install-recommends softhsm2 opensc openssl python3 python3-venv curl procps \
    && rm -rf /var/lib/apt/lists/*
# Mêmes versions de pyHanko que le bac à sable de validation (infra/bacs-a-sable/outils/Dockerfile).
RUN python3 -m venv /outils \
    && /outils/bin/pip install --no-cache-dir "pyhanko==0.25.1" "pyhanko-certvalidator==0.26.3" pkilint
ENV PATH="/outils/bin:${PATH}"
COPY --from=construction /spike/target/spike-icp.jar /spike/spike-icp.jar
COPY verifier.sh pdf_essai.py /spike/
RUN useradd --system --uid 10001 --create-home essai && mkdir -p /sortie && chown essai /sortie
USER 10001
WORKDIR /home/essai
ENTRYPOINT ["bash", "/spike/verifier.sh"]
