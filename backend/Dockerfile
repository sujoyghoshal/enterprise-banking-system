# One Dockerfile for every Spring Boot service. Build context: ./backend
#   docker build -f backend/Dockerfile --build-arg SERVICE=auth-service -t ebank/auth-service backend
ARG SERVICE

FROM maven:3.9-eclipse-temurin-21 AS build
ARG SERVICE
WORKDIR /src
# Resolve dependencies first so code changes reuse the cached layer
COPY pom.xml .
COPY common-lib/pom.xml common-lib/
COPY auth-service/pom.xml auth-service/
COPY account-service/pom.xml account-service/
RUN mvn -B -q -pl ${SERVICE} -am dependency:go-offline
COPY . .
RUN mvn -B -q -pl ${SERVICE} -am package -DskipTests \
 && cp ${SERVICE}/target/${SERVICE}-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=build /app.jar app.jar
USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
