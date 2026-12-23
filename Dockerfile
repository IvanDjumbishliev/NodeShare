# syntax=docker/dockerfile:1

FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /workspace

COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline

COPY src/main ./src/main
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S nodeshare && adduser -S nodeshare -G nodeshare

WORKDIR /app
COPY --from=build /workspace/target/*.jar /app/app.jar

USER nodeshare:nodeshare
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
