FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update \
    && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 stocklock \
    && useradd --system --uid 10001 --gid stocklock --home-dir /app --no-create-home \
        --shell /usr/sbin/nologin stocklock \
    && mkdir -p /app \
    && chown stocklock:stocklock /app

WORKDIR /app
COPY --from=build --chown=stocklock:stocklock \
    /workspace/target/stocklock-0.1.0-SNAPSHOT.jar /app/app.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
