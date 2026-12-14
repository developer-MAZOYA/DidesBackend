FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -Djava.awt.headless=true"
COPY --from=build --chown=10001:10001 /app/target/studentmanagement-0.0.1-SNAPSHOT.jar /app/dides.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/dides.jar"]
