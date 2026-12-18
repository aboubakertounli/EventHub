# Build from repo root: docker build -f platform/payment-simulator/Dockerfile .
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY contracts contracts
COPY gateway gateway
COPY services services
COPY functions functions
COPY platform platform
RUN mvn -pl platform/payment-simulator -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache wget
COPY --from=build /workspace/platform/payment-simulator/target/*.jar /app/app.jar
EXPOSE 8090
ENTRYPOINT ["java","-jar","/app/app.jar"]
