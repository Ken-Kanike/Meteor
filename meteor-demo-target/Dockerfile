# Builds the Meteor demo target image. Build from the repository root:
#   docker build -f meteor-demo-target/Dockerfile -t meteor-demo-target .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY meteor-core/pom.xml meteor-core/
COPY meteor-runner/pom.xml meteor-runner/
COPY meteor-api/pom.xml meteor-api/
COPY meteor-gateway/pom.xml meteor-gateway/
COPY meteor-demo-target/pom.xml meteor-demo-target/
RUN ./mvnw -B -ntp -q -pl meteor-demo-target -am dependency:go-offline
COPY meteor-demo-target/src meteor-demo-target/src
RUN ./mvnw -B -ntp -q -pl meteor-demo-target -am -DskipTests package \
    && cp meteor-demo-target/target/meteor-demo-target-*.jar /src/meteor-demo-target.jar \
    && java -Djarmode=tools -jar /src/meteor-demo-target.jar extract --layers --launcher --destination /src/layers

FROM eclipse-temurin:21-jre
LABEL org.opencontainers.image.title="Meteor demo target" \
      org.opencontainers.image.description="A demo shop api that slows down under load, for trying Meteor" \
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
EXPOSE 9000
# Sized for a 512 MB free instance: a small heap, few threads, virtual threads for request handling.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=64m" \
    LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${PORT:-9000}"]
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
