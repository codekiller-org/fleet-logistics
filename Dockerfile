# syntax=docker/dockerfile:1

# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Retry flaky downloads (same idea as the npm retry settings in SMS v4)
ENV MAVEN_OPTS="-Dmaven.wagon.http.retryHandler.count=5 -Daether.connector.http.retryHandler.count=5"

# Copy pom.xml first so dependencies are cached as their own layer
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn dependency:go-offline -B

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn package -DskipTests -B

# ---------- Runtime stage ----------
FROM eclipse-temurin:17-jre AS runtime
WORKDIR /app

COPY --from=build /build/target/*.jar app.jar

# NOTE: Running as root so the JVM can bind to port 80 (privileged port).
USER root

EXPOSE 80

# Build label forces Coolify to detect a new build fingerprint and rebuild
LABEL com.fleet.build.version="20261224-4"

ENV SPRING_PROFILES_ACTIVE=prod
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

# Healthcheck so Coolify/Traefik knows when the app is ready.
# Uses a TCP socket check instead of wget/curl (which aren't in eclipse-temurin:17-jre).
HEALTHCHECK --interval=15s --timeout=5s --start-period=180s --retries=10 \
  CMD (exec 3<>/dev/tcp/127.0.0.1/80) >/dev/null 2>&1 || exit 1

# Always listen on port 80 (Coolify's Traefik proxy routes to this port).
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=80 -Dserver.address=0.0.0.0 -jar app.jar"]
