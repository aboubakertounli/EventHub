# syntax=docker/dockerfile:1
# Build from the repository root: docker build -f services/notification-service/Dockerfile .
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY contracts contracts
COPY gateway gateway
COPY services services
COPY functions functions
COPY platform platform
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -pl services/notification-service -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache wget && addgroup -S app && adduser -S app -G app && mkdir -p /otel && chmod 755 /otel
ADD --chmod=644 https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v2.11.0/opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar
COPY --from=build /workspace/services/notification-service/target/*.jar /app/app.jar
# OpenTelemetry Java agent: attached through JAVA_TOOL_OPTIONS (docker-compose sets the same value and the OTEL_* settings).
ENV JAVA_TOOL_OPTIONS="-javaagent:/otel/opentelemetry-javaagent.jar" \
    OTEL_SERVICE_NAME=notification-service
USER app
EXPOSE 8085
ENTRYPOINT ["java","-jar","/app/app.jar"]