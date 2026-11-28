# Etapa 1: build reproduzível com Maven wrapper.
FROM maven:3.9.11-eclipse-temurin-21 AS build

WORKDIR /build

# Copia primeiro os arquivos de build para aproveitar o cache de dependências.
COPY pom.xml .
COPY mvnw .
COPY .mvn .mvn
RUN chmod +x mvnw
RUN ./mvnw -B -q -DskipTests dependency:go-offline

# Compila a aplicação sem rodar testes (os testes rodam no CI com Testcontainers).
COPY src src
RUN ./mvnw -B -DskipTests package

# Etapa 2: runtime enxuto, sem Maven nem código-fonte.
FROM eclipse-temurin:21-jre

RUN useradd --system --uid 10001 --create-home app
WORKDIR /app

COPY --from=build /build/target/spring-batch-demo-1.0.0.jar /app/app.jar
COPY scripts/entrypoint.sh /usr/local/bin/entrypoint.sh
RUN chmod +x /usr/local/bin/entrypoint.sh \
    && mkdir -p /dados \
    && chown -R app:app /dados

USER app
EXPOSE 8080

ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
