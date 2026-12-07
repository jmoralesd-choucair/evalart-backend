FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Wrapper and build scripts first so the dependency layer is reused until they change.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null

COPY src src
RUN ./gradlew --no-daemon bootJar -x test \
    && mkdir -p build/extracted \
    && java -Djarmode=tools -jar build/libs/*[!n].jar extract --layers --launcher --destination build/extracted

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --no-create-home app

COPY --from=build --chown=app:app /workspace/build/extracted/dependencies/ ./
COPY --from=build --chown=app:app /workspace/build/extracted/spring-boot-loader/ ./
COPY --from=build --chown=app:app /workspace/build/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=app:app /workspace/build/extracted/application/ ./

USER app
EXPOSE 8080

# The base image has no curl; bash /dev/tcp avoids installing anything.
HEALTHCHECK --interval=10s --timeout=5s --start-period=40s --retries=6 \
    CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${SERVER_PORT:-8080} && printf 'GET /actuator/health HTTP/1.0\\r\\nHost: localhost\\r\\n\\r\\n' >&3 && grep -q '\"status\":\"UP\"' <&3"]

ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
