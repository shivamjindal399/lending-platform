# syntax=docker/dockerfile:1
# One Dockerfile for every Java service. docker-compose passes MODULE (e.g. auth-service).

# ---- Build stage: identical for all services, so Docker builds it once and reuses it ----
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -q -DskipTests package

# ---- Runtime stage: small JRE image with just the one service jar ----
FROM eclipse-temurin:25-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 app
ARG MODULE
WORKDIR /app
COPY --from=build /workspace/${MODULE}/target/app.jar app.jar
USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
