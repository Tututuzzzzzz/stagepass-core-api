# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q -DskipTests package && cp target/stagepass-core-api-*.jar /app.jar

FROM eclipse-temurin:17-jre-alpine AS run
RUN apk add --no-cache su-exec \
    && addgroup -S app && adduser -S app -G app \
    && mkdir -p /data/media && chown app:app /data/media
WORKDIR /app
COPY --from=build --chown=app:app /app.jar app.jar
COPY --chmod=755 docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
# Chạy thật: ProductionGuard từ chối khởi động nếu thiếu biến bắt buộc (xem deploy/.env.example)
ENV SPRING_PROFILES_ACTIVE=prod \
    STORAGE_DIR=/data/media \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
VOLUME /data/media
EXPOSE 8090
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s CMD wget -qO- "http://127.0.0.1:${PORT:-8090}/actuator/health" >/dev/null || exit 1
# Khởi động bằng root chỉ để sửa quyền thư mục ảnh / video (ổ đĩa gắn ngoài thường thuộc root), rồi chạy Java bằng user "app"
ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]
