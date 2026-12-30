# syntax=docker/dockerfile:1

# construção: jdk e maven ficam só neste estágio, a imagem final leva só a jre
FROM eclipse-temurin:21.0.13.1_2-jdk-alpine-3.24 AS build
WORKDIR /workspace

# wrapper e pom antes do código: as dependências ficam numa camada que só muda quando o pom muda
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw -q -B dependency:go-offline

COPY src/main/ src/main/
# os testes rodam antes, no verify e no ci, porque o testcontainers precisa do docker do host
RUN ./mvnw -q -B package -Dmaven.test.skip=true \
    && cp target/streaming-api-*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# execução: o ffmpeg já vem na imagem para as fases de vídeo
FROM eclipse-temurin:21.0.13.1_2-jre-alpine-3.24
RUN apk add --no-cache ffmpeg \
    && addgroup -S -g 10001 streaming && adduser -S -D -H -u 10001 -G streaming streaming \
    && mkdir -p /data/media/originals /data/media/movies /data/media/covers /data/media/tmp \
    && chown -R 10001:10001 /data/media
WORKDIR /app

# da camada que menos muda para a que mais muda, para uma mudança no código trocar só a última
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=5 \
    CMD wget -q -O /dev/null http://localhost:8080/actuator/health || exit 1

# 40% do limite para o heap: o resto do contêiner fica para o processo do ffmpeg nas fases de vídeo
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=40", "-XX:+ExitOnOutOfMemoryError", "-Duser.timezone=UTC", "-jar", "application.jar"]
