# syntax=docker/dockerfile:1

# === Stage 1: build the jar and split it into layers ===
FROM eclipse-temurin:21-jdk AS builder
WORKDIR /build

# Maven wrapper and build config first: they change rarely
COPY .mvn/ .mvn/
COPY mvnw pom.xml checkstyle.xml ./
COPY src/ src/

# The cache mount keeps ~/.m2 between builds, so dependencies are downloaded once.
# Tests are skipped here: they need Docker (Testcontainers) and already run in CI.
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw --batch-mode package -DskipTests \
    && cp target/*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# === Stage 2: runtime image ===
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app --no-create-home app

# From least to most frequently changed, so a code change rebuilds only the last layer
COPY --from=builder /build/extracted/dependencies/ ./
COPY --from=builder /build/extracted/spring-boot-loader/ ./
COPY --from=builder /build/extracted/snapshot-dependencies/ ./
COPY --from=builder /build/extracted/application/ ./

USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
