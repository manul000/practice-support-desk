FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradle gradle
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY src src
RUN ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S support && adduser -S -G support support
WORKDIR /app
COPY --from=build /workspace/build/libs/support-desk-0.1.0.jar /app/server.jar
USER support
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/server.jar"]
