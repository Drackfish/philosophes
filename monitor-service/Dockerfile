FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
# poms de tous les modules : le reactor Maven les lit tous, même avec -pl
COPY common/pom.xml common/
COPY monitor-service/pom.xml monitor-service/
COPY philosopher-service/pom.xml philosopher-service/
COPY supervisor-service/pom.xml supervisor-service/
COPY common/src common/src
COPY monitor-service/src monitor-service/src
# sh : mvnw non exécutable dans git ; -am : construit aussi common ; cache .m2 entre builds (BuildKit)
RUN --mount=type=cache,target=/root/.m2 \
    sh mvnw -B -q -pl monitor-service -am package -DskipTests

# image finale : JRE + jar seulement
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/monitor-service/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
