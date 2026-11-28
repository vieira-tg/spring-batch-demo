# CONTEXT.md

## Cenário

Uma fintech fictícia chamada **Conta Clara** recebe arquivos CSV de transações financeiras
gerados por parceiros diferentes. O arquivo pode ter 100 mil ou 1 milhão de linhas e,
eventualmente, chega com problemas:

- valor não numérico;
- data inválida;
- campo obrigatório vazio;
- `id_externo` repetido.

O objetivo é importar o máximo de linhas válidas, registrar as rejeitadas com o motivo, não
duplicar transações e conseguir retomar a importação exatamente de onde parou caso o processo
falhe.

> Todos os nomes, contas, valores e descrições são fictícios. Nenhum dado real é usado.

## Formato do CSV

Cabeçalho obrigatório:

```csv
id_externo,conta,data,valor,categoria,descricao
```

- `id_externo`: identificador único da transação no sistema de origem.
- `conta`: identificador fictício da conta (ex.: `ACC-000123`).
- `data`: formato ISO `AAAA-MM-DD`.
- `valor`: decimal com ponto (ex.: `1234.56`), sem separador de milhar.
- `categoria`: `ALIMENTACAO`, `TRANSPORTE`, `MORADIA`, `LAZER`, `SAUDE`, `EDUCACAO` ou `OUTROS`.
- `descricao`: texto livre, sem vírgulas.

O gerador cria arquivos de 100 mil e 1 milhão de linhas com casos inválidos e duplicados
distribuídos de forma determinística (seed fixa). O prefixo do `id_externo` inclui a quantidade de
linhas (`TX100000-...` e `TX1000000-...`), de modo que arquivos de tamanhos diferentes não colidam
entre si. A duplicidade proposital continua dentro de cada arquivo.

## Escopo funcional

1. Gerar CSV grande fictício.
2. Importar via job orientado a chunk.
3. Validar e normalizar cada linha.
4. Gravar transações em lote.
5. Registrar linhas rejeitadas com número da linha, conteúdo bruto e motivo.
6. Tratar duplicidade de `id_externo` de forma idempotente.
7. Simular falha em uma linha configurável e provar o restart.
8. Gerar relatório de conciliação.
9. Comparar tamanhos de chunk e processamento paralelo.
10. Consultar execuções por REST e métricas por Actuator.

## Fora de escopo

- Autenticação/autorização na API (demonstração local).
- Múltiplos formatos de arquivo além de CSV.
- Regras fiscais, contábeis ou financeiras reais.
- Integração com sistemas externos reais.
- Alta disponibilidade, Kubernetes ou mensageria.

## Glossário

| Termo | Significado |
|---|---|
| Chunk | Unidade de leitura/processamento/escrita confirmada em uma transação. |
| Skip | Item descartado sem interromper o job, dentro de um limite. |
| Restart | Nova execução de um `JobInstance` que falhou, retomando o estado persistido. |
| JobInstance | Identidade lógica do job, definida pelos parâmetros identificadores. |
| JobExecution | Cada tentativa de execução de um `JobInstance`. |
| StepExecution | Cada execução de um step dentro de um `JobExecution`. |
| Conciliação | Comparação entre linhas lidas, gravadas, rejeitadas e duplicadas. |
| Idempotência | Reexecutar sem criar duplicatas. |

## Estado atual

- Projeto criado do zero em 2026-11-28.
- Versões conferidas no Maven Central.
- Documentos de regras, arquitetura, contexto e tarefa criados.
- Implementação concluída: job, skip, restart, relatório, gerador de CSV, API REST, métricas, Docker, Compose e CI.
- Suíte com 14 testes: unitários do processor/gerador e integração com Testcontainers cobrindo job completo, motivos de rejeição, restart, idempotência e API. A última execução completa foi verde; a validação final com Docker está registrada em `CURRENT_TASK.md`.
- README com benchmarks reais, diagramas, comandos e roteiro de restart concluído.

## Máquina de referência dos benchmarks

- Windows 10, Intel Core i5-9400 (6 núcleos físicos), 16 GB de RAM.
- JDK 21.0.2; aplicação executada no Windows.
- PostgreSQL 14.24 no WSL2 (ext4) para as medições, isolando o ruído de I/O do Docker Desktop.
- O Compose e os testes de integração usam PostgreSQL 17 em container.
- Os tempos do README são medições reais desta máquina, não valores teóricos.
