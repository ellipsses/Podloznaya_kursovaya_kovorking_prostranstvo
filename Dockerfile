FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml lombok.config ./
COPY src ./src

# Интеграционные тесты запускаются отдельно, когда доступна тестовая БД.
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

RUN groupadd --gid 10001 app \
    && useradd --uid 10001 --gid app --no-create-home --shell /usr/sbin/nologin app \
    && mkdir -p /app/logs \
    && chown app:app /app/logs

COPY --from=build --chown=app:app /build/target/*.jar /app/coworking.jar

USER app
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/coworking.jar"]
