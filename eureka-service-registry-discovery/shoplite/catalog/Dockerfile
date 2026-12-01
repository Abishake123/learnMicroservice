# syntax=docker/dockerfile:1

# ---- Stage 1: build the jar and split it into layers ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# Copy only the build descriptor first so the dependency download is cached
# until pom.xml actually changes.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q dependency:go-offline

COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q -DskipTests package \
 && cp target/*.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ---- Stage 2: small runtime image (JRE only, non-root) ----
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --no-create-home spring
USER spring

# Least-changing layers first => best Docker layer cache reuse on rebuilds.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

EXPOSE 8091
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
