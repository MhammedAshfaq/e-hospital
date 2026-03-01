FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /workspace
COPY . .

ARG MODULE_NAME
ARG APP_JAR

RUN chmod +x mvnw \
    && ./mvnw -pl "${MODULE_NAME}" -am clean package -Dmaven.test.skip=true -DskipTests -DskipITs \
    && cp "${MODULE_NAME}/target/${APP_JAR}" /workspace/app.jar

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

ARG OTEL_JAVA_AGENT_VERSION=2.20.1
ARG APP_PORT=8080
ENV JAVA_OPTS=""

COPY --from=builder /workspace/app.jar /app/app.jar
RUN mkdir -p /otel \
    && wget -q -O /otel/opentelemetry-javaagent.jar \
    "https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_JAVA_AGENT_VERSION}/opentelemetry-javaagent.jar"

EXPOSE ${APP_PORT}

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
