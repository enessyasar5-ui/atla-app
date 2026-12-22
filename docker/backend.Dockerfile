# Backend: jar host'ta derlenir (.\scripts\maven.ps1 -DskipTests package), burada sadece calisir.
FROM eclipse-temurin:21-jre
# Windows kok sertifikalari (antivirus/proxy HTTPS'i yeniden imzaliyor -> Google Routes PKIX hatasi olmasin)
# "cert[s]": klasor yoksa (yeni klon, CI) build hata vermesin diye; Dockerfile da kopyalanir ki en az bir dosya bulunsun
COPY docker/backend.Dockerfile docker/cert[s]/ /tmp/certs/
RUN for f in /tmp/certs/*.crt; do \
      keytool -importcert -noprompt -cacerts -storepass changeit -alias "win-$(basename $f .crt)" -file "$f" >/dev/null 2>&1 || true; \
    done && rm -rf /tmp/certs
WORKDIR /app
COPY target/social-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
# Uygulama root olarak calismaz: koddaki bir acik konteynerde tam yetki vermesin
RUN useradd --system --uid 10001 --no-create-home --shell /usr/sbin/nologin atla
USER 10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
