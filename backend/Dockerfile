# Build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

# Run
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# Azure Monitor (Application Insights) Java agent; it only sends data when
# APPLICATIONINSIGHTS_CONNECTION_STRING is set, which the Bicep template does.
ARG AI_AGENT_VERSION=3.7.11
ADD https://repo1.maven.org/maven2/com/microsoft/azure/applicationinsights-agent/${AI_AGENT_VERSION}/applicationinsights-agent-${AI_AGENT_VERSION}.jar /app/applicationinsights-agent.jar
COPY --from=build /src/target/rosterly-api.jar /app/app.jar
RUN addgroup -S app && adduser -S app -G app && chown -R app:app /app
USER app
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -javaagent:/app/applicationinsights-agent.jar"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
