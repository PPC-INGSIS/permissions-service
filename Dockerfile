FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

ARG GITHUB_ACTOR

COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle

RUN --mount=type=secret,id=github_token \
    GITHUB_ACTOR="$GITHUB_ACTOR" GITHUB_TOKEN="$(cat /run/secrets/github_token)" \
    ./gradlew dependencies --no-daemon

COPY src src
# bootJar depende de copyNewRelicAgent, que deja el jar del agente en build/newrelic/
RUN --mount=type=secret,id=github_token \
    GITHUB_ACTOR="$GITHUB_ACTOR" GITHUB_TOKEN="$(cat /run/secrets/github_token)" \
    ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --no-create-home --shell /usr/sbin/nologin app
COPY --from=build --chown=app:app /app/build/libs/*SNAPSHOT.jar app.jar
COPY --from=build --chown=app:app /app/build/newrelic/newrelic.jar newrelic.jar
COPY --chown=app:app newrelic/newrelic.yml newrelic.yml
USER app

# Spring y el healthcheck leen esta misma variable
ENV SERVER_PORT=8080
EXPOSE ${SERVER_PORT}

# readiness y no /actuator/health: ese incluye Postgres, y una caída de la base
# reiniciaría la app en loop
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=3 \
    CMD wget -q -O /dev/null "http://127.0.0.1:${SERVER_PORT}/actuator/health/readiness" || exit 1

# Sin NEW_RELIC_LICENSE_KEY el agente no manda nada y la app arranca igual
ENTRYPOINT ["java", "-javaagent:/app/newrelic.jar", "-jar", "app.jar"]
