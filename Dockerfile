# Build stage: needs Maven and a full JDK
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# Dependencies first, so Docker reuses this layer until pom.xml changes
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Tests run before the image is built, not inside it
RUN mvn -B -q package -DskipTests

# Run stage: only a Java runtime and the jar
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system app && mkdir data && chown app data
COPY --from=build /build/target/job-tracker-api-*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
