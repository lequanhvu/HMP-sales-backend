# ==============================================================================
# Multi-stage Dockerfile for sales-backend (Java 21 + Spring Boot 4)
# ==============================================================================

FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /app

# Tải dependencies trước để tận dụng Docker layer cache
COPY pom.xml .
COPY .mvn .mvn
COPY mvnw .
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# Copy mã nguồn và đóng gói file JAR (bỏ qua test vì đã chạy CI/local trước khi build)
COPY src src
RUN ./mvnw package -DskipTests -B

# ------------------------------------------------------------------------------
# Runtime image siêu nhẹ với non-root user
# ------------------------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=builder /app/target/*.jar app.jar
RUN chown appuser:appgroup app.jar

USER appuser

EXPOSE 8080

ENV JAVA_OPTS="-Xms512m -Xmx1280m -XX:+UseG1GC"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
