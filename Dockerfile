# ---- Stage 1: build the jar with Maven ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Copy pom.xml first and download dependencies, so Docker can cache this slow step
# and reuse it when only the source code changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Tests already run in CI against a real Postgres, so skip them here.
RUN mvn -B -q -DskipTests package

# ---- Stage 2: small runtime image with just the JRE and the jar ----
FROM eclipse-temurin:21-jre
WORKDIR /app
# Don't run as root inside the container.
RUN useradd --system --uid 1001 jobtrail
USER jobtrail
COPY --from=build /app/target/jobtrail.jar app.jar
EXPOSE 8080
# Free hosting has ~512 MB of RAM: cap the heap and use the low-overhead Serial GC.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
