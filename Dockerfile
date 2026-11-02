# Stage 1: build the jar with the Maven wrapper (no Maven needed on the machine).
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# Copy only what the dependency download needs first, so Docker can cache it between builds.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline

COPY src src
RUN ./mvnw -q -B -DskipTests package

# Stage 2: a small runtime image that runs as a normal user, not as root.
FROM eclipse-temurin:21-jre
RUN useradd --system --create-home --home-dir /app app
WORKDIR /app
COPY --from=build /build/target/connectly-*.jar app.jar
# Uploaded profile images (STORAGE_PROVIDER=local) are written here; compose mounts a volume on it.
RUN mkdir -p /app/uploads && chown -R app:app /app
USER app

EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
