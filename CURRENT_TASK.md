# CURRENT_TASK.md

Tarefa atual: construir o repositório público `spring-batch-demo` do zero.

## Etapas

- [x] Passo zero: criar `AI_RULES.md`, `ARCHITECTURE.md`, `CONTEXT.md` e `CURRENT_TASK.md`.
- [x] Verificar versões estáveis (Spring Boot 3.5.16, Spring Batch 5.2.6, Java 21).
- [ ] Etapa 1: esqueleto Maven, configuração base, `.gitignore`, `.env.example`, licença.
- [ ] Etapa 2: schema Flyway, domínio, reader, processor, writer e skip.
- [ ] Etapa 3: job, restart, relatório de conciliação, runner CLI.
- [ ] Etapa 4: gerador de CSV, REST de status, métricas.
- [ ] Etapa 5: testes unitários e de integração com Testcontainers.
- [ ] Etapa 6: step paralelo opcional.
- [ ] Etapa 7: Dockerfile, docker-compose, GitHub Actions.
- [ ] Etapa 8: benchmarks reais, README completo, revisão final e push.

## Critérios de pronto

- `./mvnw verify` passa.
- `docker compose up --build` gera o CSV e executa o job.
- Restart comprovado por teste automatizado e roteiro no README.
- CI verde.
- README com diagrama Mermaid, comandos, tabela real de tempos por chunk e passo a passo do restart.
- Sem segredos e sem dados reais.
