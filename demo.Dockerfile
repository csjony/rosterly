# The public demo as one image: the Angular app built into the Spring Boot jar, the
# "demo" profile (made-up data reloaded at every start, one-click sign-in), sized for a
# 512 MB free instance. The Azure deployment uses backend/Dockerfile and Static Web Apps.

FROM node:22-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend ./
RUN npx ng build --configuration production

FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /src
COPY backend/pom.xml .
# Maven Central sometimes answers "too many requests" to a shared builder: wait and ask again.
RUN for wait in 15 45 90 0; do \
      mvn -B -q -U dependency:go-offline && exit 0; [ $wait = 0 ] || sleep $wait; \
    done; exit 1
COPY backend/src ./src
COPY --from=web /web/dist/rosterly-web/browser ./src/main/resources/static
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=api /src/target/rosterly-api.jar /app/app.jar
COPY deploy/demo-start.sh /app/start.sh
RUN addgroup -S app && adduser -S app -G app && chown -R app:app /app && chmod +x /app/start.sh
USER app
ENV SPRING_PROFILES_ACTIVE=demo \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
EXPOSE 8080
ENTRYPOINT ["/app/start.sh"]
