#!/bin/sh
# Gera um CSV fictício usando o mesmo jar da aplicação.
# Uso: scripts/gerar-csv.sh [linhas] [saida]
set -eu

LINHAS="${1:-100000}"
SAIDA="${2:-dados/transacoes-${LINHAS}.csv}"
JAR="${JAR:-target/spring-batch-demo-1.0.0.jar}"

if [ ! -f "$JAR" ]; then
    echo "Jar não encontrado em $JAR. Rode ./mvnw -DskipTests package antes."
    exit 1
fi

java -jar "$JAR" \
    --spring.profiles.active=gerador \
    --spring.main.web-application-type=none \
    --app.gerador.linhas="$LINHAS" \
    --app.gerador.saida="$SAIDA"
