FROM maven:3.9-eclipse-temurin-21 AS build

ARG APP_MODULE
WORKDIR /workspace
COPY ${APP_MODULE}/pom.xml ./pom.xml
COPY ${APP_MODULE}/src/main ./src/main
RUN mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --create-home parcelpath
WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/target/*.jar /app/app.jar
USER 10001:10001
ENV SERVER_PORT=8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 CMD curl --fail --silent http://127.0.0.1:$SERVER_PORT/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-Duser.timezone=UTC", "-jar", "/app/app.jar"]
