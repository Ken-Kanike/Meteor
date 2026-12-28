# Builds the Meteor runner image. Build from the repository root:
#   docker build -f meteor-runner/Dockerfile -t meteor-runner .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY meteor-core/pom.xml meteor-core/
COPY meteor-runner/pom.xml meteor-runner/
COPY meteor-api/pom.xml meteor-api/
COPY meteor-gateway/pom.xml meteor-gateway/
COPY meteor-demo-target/pom.xml meteor-demo-target/
RUN ./mvnw -B -ntp -q -pl meteor-runner -am dependency:go-offline
COPY meteor-core/src meteor-core/src
COPY meteor-runner/src meteor-runner/src
RUN ./mvnw -B -ntp -q -pl meteor-runner -am -DskipTests package \
    && cp meteor-runner/target/meteor-runner-*.jar /src/meteor-runner.jar

FROM eclipse-temurin:21-jre
LABEL org.opencontainers.image.title="Meteor runner" \
      org.opencontainers.image.description="Runs Meteor load tests for Apache JMeter on your own machine" \
      org.opencontainers.image.source="https://github.com/Ken-Kanike/Meteor" \
      org.opencontainers.image.licenses="MIT"
RUN groupadd --system meteor && useradd --system --gid meteor --home-dir /work meteor \
    && mkdir -p /work && chown meteor:meteor /work
WORKDIR /work
COPY --from=build /src/meteor-runner.jar /opt/meteor/meteor-runner.jar
COPY LICENSE NOTICE /opt/meteor/
USER meteor
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["java", "-jar", "/opt/meteor/meteor-runner.jar"]
CMD ["--help"]
