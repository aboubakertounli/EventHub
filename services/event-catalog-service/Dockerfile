# Build from repo root: docker build -f services/event-catalog-service/Dockerfile .
# The OpenTelemetry agent is attached via JAVA_TOOL_OPTIONS (see docker-compose.yml).
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY contracts contracts
COPY gateway gateway
COPY services services
COPY functions functions
COPY platform platform
RUN mvn -pl services/event-catalog-service -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache wget
ADD https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v2.11.0/opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar
COPY --from=build /workspace/services/event-catalog-service/target/*.jar /app/app.jar
EXPOSE 8082
ENTRYPOINT ["java","-jar","/app/app.jar"]