# syntax=docker/dockerfile:1

# --- Stage 1: Build Spring Boot JAR with Maven + Eclipse Temurin JDK 26 ---
FROM maven:3.9-eclipse-temurin-26 AS builder

WORKDIR /build

# Copy pom.xml and Maven mirror settings first to leverage Docker layer caching
# (omit -q so dependency resolution issues remain diagnosable in build logs)
COPY pom.xml maven-settings.xml ./
RUN mvn -B -s /build/maven-settings.xml dependency:go-offline

# Copy application source and package (tests are run outside Docker image build)
COPY src ./src
RUN mvn -B -s /build/maven-settings.xml -DskipTests package \
    && jar_count="$(find target -maxdepth 1 -type f -name 'worksphere-backend-*.jar' ! -name '*.original' | wc -l)" \
    && test "$jar_count" -eq 1 \
    && mv target/worksphere-backend-*.jar target/app.jar

# --- Stage 2: Minimal Runtime with Eclipse Temurin JRE 26 ---
FROM eclipse-temurin:26-jre AS runtime

RUN groupadd --system worksphere \
    && useradd --system --gid worksphere --create-home --home-dir /app worksphere

WORKDIR /app

COPY --from=builder --chown=worksphere:worksphere /build/target/app.jar /app/app.jar

USER worksphere

# Memory limits tuned for 512 MB containers (heap + metaspace + code cache + 512 KB stacks)
# Trade-off: lower ceiling than default JVM sizing; override via JAVA_TOOL_OPTIONS on larger plans.
ENV JAVA_TOOL_OPTIONS="-Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=64m -Xss512k" \
    PORT="8080"

EXPOSE 8080

# Configure Render's HTTP health check against GET /actuator/health/liveness
# (avoids pinging PostgreSQL on every probe so Neon Free can scale to zero).
# Use GET /actuator/health/readiness to verify database connectivity.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
