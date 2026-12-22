# --- Stage 1: Build ---
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app

# Copia apenas os arquivos do Maven primeiro para aproveitar o cache de dependencias
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
RUN ./mvnw dependency:go-offline -B

# Agora copia o codigo-fonte e empacota o JAR
COPY src ./src
RUN ./mvnw package -DskipTests -B

# --- Stage 2: Runtime ---
FROM eclipse-temurin:25-jre-alpine AS runtime
WORKDIR /app

# Cria usuario nao-root (boa pratica de seguranca em containers)
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build --chown=appuser:appgroup /app/target/*.jar app.jar

USER appuser

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=5 \
  CMD sh -c 'wget -qO- "http://localhost:${PORT:-8080}/health" > /dev/null || exit 1'

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]