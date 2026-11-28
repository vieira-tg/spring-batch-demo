#!/bin/sh
# Gera os CSVs de demonstração caso ainda não existam no volume e inicia a aplicação.
set -eu

DIRETORIO_DADOS="${DIRETORIO_DADOS:-/dados}"
APP_JAR="${APP_JAR:-/app/app.jar}"
ARQUIVO_100K="${DIRETORIO_DADOS}/transacoes-100k.csv"
ARQUIVO_1M="${DIRETORIO_DADOS}/transacoes-1m.csv"

gerar_se_ausente() {
    ARQUIVO="$1"
    LINHAS="$2"

    if [ -s "$ARQUIVO" ]; then
        echo "[entrypoint] CSV já existe: $ARQUIVO"
        return
    fi

    echo "[entrypoint] Gerando CSV com $LINHAS linhas em $ARQUIVO"
    java -jar "$APP_JAR" \
        --spring.profiles.active=gerador \
        --app.gerador.linhas="$LINHAS" \
        --app.gerador.saida="$ARQUIVO"
}

gerar_se_ausente "$ARQUIVO_100K" 100000
gerar_se_ausente "$ARQUIVO_1M" 1000000

# Os argumentos do compose (por exemplo --arquivo=/dados/transacoes-100k.csv) são repassados.
exec java -jar "$APP_JAR" "$@"
