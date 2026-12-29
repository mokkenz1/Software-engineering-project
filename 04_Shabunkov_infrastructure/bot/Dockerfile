FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY backend/pom.xml backend/pom.xml
COPY bot/pom.xml bot/pom.xml
COPY common common
COPY bot bot
RUN --mount=type=cache,target=/root/.m2 mvn -q -pl bot -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/bot/target/bot-*.jar app.jar
ENV JAVA_OPTS="-Xmx192m"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
