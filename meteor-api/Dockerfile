# Builds the Meteor api image. Build from the repository root:
#   docker build -f meteor-api/Dockerfile -t meteor-api .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY meteor-core/pom.xml meteor-core/
COPY meteor-runner/pom.xml meteor-runner/
COPY meteor-api/pom.xml meteor-api/
COPY meteor-gateway/pom.xml meteor-gateway/
COPY meteor-demo-target/pom.xml meteor-demo-target/
RUN ./mvnw -B -ntp -q -pl meteor-api -am dependency:go-offline
COPY meteor-core/src meteor-core/src
COPY meteor-api/src meteor-api/src
RUN ./mvnw -B -ntp -q -pl meteor-api -am -DskipTests package \
    && cp meteor-api/target/meteor-api-*.jar /src/meteor-api.jar \
    && java -Djarmode=tools -jar /src/meteor-api.jar extract --layers --launcher --destination /src/layers

FROM eclipse-temurin:21-jre
LABEL org.opencontainers.image.title="Meteor api" \
      org.opencontainers.image.description="Web api for Meteor, the AI-assisted runner for Apache JMeter tests" \
      org.opencontainers.image.source="https://github.com/Ken-Kanike/Meteor" \
      org.opencontainers.image.licenses="MIT"
RUN groupadd --system --gid 10001 meteor && useradd --system --uid 10001 --gid meteor --no-create-home meteor
WORKDIR /app
COPY --from=build /src/layers/dependencies/ ./
COPY --from=build /src/layers/spring-boot-loader/ ./
COPY --from=build /src/layers/snapshot-dependencies/ ./
COPY --from=build /src/layers/application/ ./
COPY LICENSE NOTICE /app/
# A numeric user lets Kubernetes confirm the container runs as non-root.
USER 10001
EXPOSE 8080
# Sized for a 512 MB free instance: a small heap, few threads, virtual threads for request handling.
# Logs are JSON in Elastic Common Schema, with request, trace and span ids, ready for Kibana or Loki.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=64m" \
    LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${PORT:-8080}"]
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
