FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY transaction-service/pom.xml ./pom.xml
COPY transaction-service/src ./src
RUN mvn -B -ntp verify

FROM eclipse-temurin:25-jre AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 spring \
    && useradd --uid 10001 --gid spring --home-dir /app --no-create-home --shell /usr/sbin/nologin spring
WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/target/*.jar /app/app.jar
USER 10001:10001
EXPOSE 8083
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=5 CMD curl -fsS "http://127.0.0.1:${PORT:-8083}/actuator/health" || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=55.0", "-XX:InitialRAMPercentage=10.0", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
