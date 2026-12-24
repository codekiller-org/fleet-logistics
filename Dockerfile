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

# Run as a non-root user
RUN groupadd --system spring && useradd --system --gid spring spring

COPY --from=build --chown=spring:spring /build/target/*.jar app.jar
USER spring

EXPOSE 8080

# Build label forces Coolify to detect a new build fingerprint and rebuild
LABEL com.fleet.build.version="20261224-2"

ENV SPRING_PROFILES_ACTIVE=prod
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

# Healthcheck so Coolify/Traefik knows when the app is ready.
# Spring Boot has no default actuator endpoint, so we check if port 8080 accepts connections.
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD wget --spider -q http://localhost:8080/ || exit 1

# Always listen on port 8080 (Coolify's Traefik proxy routes to this port).
# Do NOT use ${PORT} — Coolify may inject a different PORT that Traefik doesn't expect.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=8080 -Dserver.address=0.0.0.0 -jar app.jar"]
