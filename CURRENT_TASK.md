# CURRENT_TASK.md

Tarefa atual: construir o repositório público `spring-batch-demo` do zero.

## Etapas

- [x] Passo zero: criar `AI_RULES.md`, `ARCHITECTURE.md`, `CONTEXT.md` e `CURRENT_TASK.md`.
- [x] Verificar versões estáveis (Spring Boot 3.5.16, Spring Batch 5.2.6, Java 21).
- [x] Etapa 1: esqueleto Maven, configuração base, `.gitignore`, `.env.example`, licença.
- [x] Etapa 2: schema Flyway, domínio, reader, processor, writer e skip.
- [x] Etapa 3: job, restart, relatório de conciliação, runner CLI.
- [x] Etapa 4: gerador de CSV, REST de status, métricas.
- [x] Etapa 5: testes unitários e de integração com Testcontainers.
- [x] Etapa 6: step paralelo opcional.
- [x] Etapa 7: Dockerfile, docker-compose, GitHub Actions.
- [x] Etapa 8: benchmarks reais, README completo e revisão final.
- [x] Etapa 9: push do repositório público para o GitHub.
- [x] `./mvnw verify` verde no CI do GitHub (run 4).
- [ ] Validação manual final do `docker compose up --build` com Docker Desktop ativo.

## Pendências de validação manual

O Docker Desktop da máquina de desenvolvimento ficou indisponível após as medições (engine retornando
HTTP 500). O `./mvnw verify` foi executado com sucesso no CI (run 4), cobrindo build, testes
unitários e testes de integração com Testcontainers. Falta apenas validar o Compose localmente:

```bash
cp .env.example .env
docker compose up --build
```

A última execução completa da suíte antes do ajuste final do writer passou com 14 testes verdes.
Após o ajuste, os jobs de 100 mil e 1 milhão foram executados manualmente contra PostgreSQL,
inclusive no modo paralelo, com relatório de conciliação correto.

## Critérios de pronto

- `./mvnw verify` passa.
- `docker compose up --build` gera o CSV e executa o job.
- Restart comprovado por teste automatizado e roteiro no README.
- CI verde.
- README com diagrama Mermaid, comandos, tabela real de tempos por chunk e passo a passo do restart.
- Sem segredos e sem dados reais.
