FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
ARG MODULE
RUN --mount=type=cache,id=ebank-maven-repository,target=/root/.m2/repository,sharing=locked \
    mvn -B -f "$MODULE/pom.xml" -DskipTests package && cp $(find "$MODULE/target" -maxdepth 1 -name '*.jar' ! -name '*sources*' ! -name '*javadoc*' | head -1) /app.jar
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app.jar app.jar
ENTRYPOINT ["java","-jar","app.jar"]
