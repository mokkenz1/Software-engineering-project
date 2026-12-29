# Контекст сборки — корень репозитория (нужен модуль common)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY backend/pom.xml backend/pom.xml
COPY bot/pom.xml bot/pom.xml
COPY common common
COPY backend backend
RUN --mount=type=cache,target=/root/.m2 mvn -q -pl backend -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN which curl || (apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*)
WORKDIR /app
COPY --from=build /src/backend/target/backend-*.jar app.jar
ENV JAVA_OPTS="-Xmx256m"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
