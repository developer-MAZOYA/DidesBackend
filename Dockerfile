FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update && apt-get install -y --no-install-recommends \
    libvips-tools libheif-plugin-libde265 libheif-plugin-aomdec \
    && rm -rf /var/lib/apt/lists/*
RUN --mount=type=bind,from=build,source=/app/src/test/resources/portrait-sample.heic,target=/tmp/portrait-sample.heic \
    VIPS_BLOCK_UNTRUSTED=1 vipsheader /tmp/portrait-sample.heic | grep '240x320' \
    && VIPS_BLOCK_UNTRUSTED=1 vipsthumbnail --size '1600x1600>' -o /tmp/portrait-test.png /tmp/portrait-sample.heic \
    && rm /tmp/portrait-test.png
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -Djava.awt.headless=true"
COPY --from=build --chown=10001:10001 /app/target/studentmanagement-0.0.1-SNAPSHOT.jar /app/dides.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/dides.jar"]
