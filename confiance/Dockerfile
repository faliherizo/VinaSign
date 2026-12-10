# Image des services de confiance (VS-151) : JRE 21, compte non privilégié, couches Spring Boot extraites. Le jar est
# construit par la CI (mvn verify), jamais dans l'image. Deux ports : interne (mTLS) et public (HTTP).
FROM eclipse-temurin:21-jre-alpine AS extraction
WORKDIR /extraction
COPY target/vinasign-confiance-*.jar application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --launcher --destination couches

FROM eclipse-temurin:21-jre-alpine
# chronyc seulement (VS-161) : le service lit chronyd de l'hôte par son socket monté en lecture (infra/helm/confiance).
# Correctifs Alpine publiés après l'image de base : la porte Trivy refuse toute CVE HIGH corrigée en amont.
RUN apk upgrade --no-cache && apk add --no-cache chrony && rm -f /etc/chrony/chrony.conf
RUN addgroup -S -g 10001 vinasign && adduser -S -u 10001 -G vinasign vinasign
WORKDIR /application
COPY --from=extraction /extraction/couches/dependencies/ ./
COPY --from=extraction /extraction/couches/spring-boot-loader/ ./
COPY --from=extraction /extraction/couches/snapshot-dependencies/ ./
COPY --from=extraction /extraction/couches/application/ ./
USER 10001:10001
EXPOSE 8443 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Djava.io.tmpdir=/tmp", "org.springframework.boot.loader.launch.JarLauncher"]
