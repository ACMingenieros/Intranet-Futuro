# Backend: solo la API Spring Boot. No incluye el frontend.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN mkdir -p /datos/fotos && chown -R 10001:10001 /datos
ENV SIGA_FOTOS_DIR=/datos/fotos
COPY --from=build /workspace/target/siga-api-0.0.1-SNAPSHOT.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
