# Single-container build for free hosting (Render, Railway, Fly.io, Koyeb).
# Builds the React app, drops it into Spring Boot's static folder, and serves
# everything from ONE port. docker-compose.yml (two containers) is unchanged
# and remains the documented way to run it locally.

FROM node:20-alpine AS web
WORKDIR /web
COPY frontend/package.json ./
RUN npm install
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /src
COPY backend/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
# The built frontend becomes Spring Boot's static content, so /api and the UI
# share an origin and no proxy or CORS config is needed in production.
COPY --from=web /web/dist ./src/main/resources/static
RUN mvn -q -B clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=api /src/target/asha-saathi-1.0.0.jar app.jar
ENV PORT=8080
EXPOSE 8080
# Hosts inject their own PORT; default to 8080 when they don't.
ENTRYPOINT ["sh","-c","java -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
