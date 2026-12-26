# TokenLine — Render / any Docker host (Java 21, Spring Boot jar)
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /app
COPY gradlew gradle.properties settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
COPY src ./src
RUN chmod +x gradlew && ./gradlew bootJar -q

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /app/build/libs/digital-queue-backend.jar /app/app.jar
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=local,render
ENTRYPOINT ["java", "-jar", "/app/app.jar"]