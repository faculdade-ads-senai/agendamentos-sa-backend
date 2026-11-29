FROM maven:3.10.2-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./pom.xml
COPY src/main ./src/main
RUN mvn --batch-mode --no-transfer-progress -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
RUN groupadd --system --gid 10001 agenda \
    && useradd --system --uid 10001 --gid agenda --home-dir /app agenda
COPY --from=build --chown=10001:10001 /workspace/target/*.jar /app/app.jar
COPY --chown=10001:10001 --chmod=755 docker/start.sh /app/start.sh
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["/app/start.sh"]
