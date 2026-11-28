# ARCHITECTURE.md

## Objetivo

Demonstrar, com um domínio fictício, a importação de um CSV grande de transações financeiras
usando Spring Batch com:

- leitura orientada a chunks;
- validação e normalização no `ItemProcessor`;
- escrita em lote com `JdbcBatchItemWriter`;
- skip de erros de parse e de validação, com limite configurável;
- persistência de linhas rejeitadas;
- idempotência por `id_externo` (`ON CONFLICT DO NOTHING`);
- restart a partir do último chunk confirmado;
- relatório de conciliação;
- execução paralela opcional;
- métricas e endpoint de consulta de execuções.

## Stack

- Java 21
- Maven 3.9.11 (wrapper)
- Spring Boot 3.5.16
- Spring Batch 5.2.6
- Spring JDBC / `JdbcTemplate` e `JdbcBatchItemWriter`
- PostgreSQL 17 (dados e `JobRepository`)
- Flyway 11.7.2
- Actuator + Micrometer/Prometheus
- Testcontainers 1.21.4 + JUnit 5
- Docker multi-stage + Docker Compose
- GitHub Actions

As versões foram conferidas no Maven Central em 2026-11-28. O Spring Boot 3.5.16 é a última
versão da linha 3.x e gerencia Spring Batch 5.2.6, Flyway 11.7.2, Testcontainers 1.21.4 e
PostgreSQL JDBC 42.7.11.

## Visão de componentes

```text
┌──────────────────────────────────────────────────────────────────────┐
│ Aplicação Spring Boot                                                │
│                                                                      │
│  CLI (args) ──► ImportacaoJobRunner ──► JobLauncher ──► Job           │
│  REST /api/execucoes ──► ConsultaExecucoesService ──► JobExplorer     │
│  Actuator /actuator/metrics, /actuator/prometheus                    │
│                                                                      │
│  Job: importarTransacoes                                             │
│    Step 1: importarTransacoes (chunk)                                │
│      FlatFileItemReader<TransacaoCsv>                                │
│        └─ TransacaoLineMapper                                        │
│             ├─ DelimitedLineTokenizer                                │
│             └─ TransacaoFieldSetMapper (explícito)                   │
│      TransacaoItemProcessor (validação + normalização)               │
│      JdbcBatchItemWriter<Transacao> (INSERT ... ON CONFLICT)         │
│      SkipListener ──► linha_rejeitada                                │
│    Step 2: gerarRelatorioConciliacao (Tasklet)                       │
│      └─ relatorio_conciliacao                                        │
└──────────────────────────────────────────────────────────────────────┘
              │                                  │
              ▼                                  ▼
     PostgreSQL: transacao,            batch_job_instance,
     linha_rejeitada, importacao,      batch_job_execution,
     relatorio_conciliacao             batch_step_execution...
```

## Fluxo do job

```mermaid
flowchart TD
    A[JobLauncher] --> B[Job importarTransacoes]
    B --> C[Step 1: importarTransacoes]
    C --> D[FlatFileItemReader]
    D -->|linha CSV| E[TransacaoFieldSetMapper]
    E --> F[TransacaoItemProcessor]
    F -->|válida| G[JdbcBatchItemWriter]
    F -->|inválida| H[SkipListener]
    D -->|erro de parse| H
    G -->|INSERT ON CONFLICT DO NOTHING| I[(transacao)]
    G -->|atualiza contadores| J[(importacao)]
    H -->|INSERT ON CONFLICT DO NOTHING| K[(linha_rejeitada)]
    C -->|falha simulada na linha N| L[Job falha]
    L -->|mesmos parâmetros identificadores| D
    D -->|saveState: retoma no último chunk confirmado| C
    C --> M[Step 2: gerarRelatorioConciliacao]
    M --> N[(relatorio_conciliacao)]
```

## Modelo de dados

### `transacao`

- `id` bigserial PK
- `id_externo` varchar(64) **unique** (chave de idempotência)
- `conta` varchar(32)
- `data` date
- `valor` numeric(15,2)
- `categoria` varchar(32)
- `descricao` varchar(255)
- `numero_linha` bigint (linha física do CSV)
- `job_instance_id` bigint
- `job_execution_id` bigint
- `criado_em` timestamptz

Índices: `id_externo` (unique), `job_instance_id`, `job_execution_id`.

### `linha_rejeitada`

- `id` bigserial PK
- `job_instance_id` bigint
- `job_execution_id` bigint
- `numero_linha` bigint
- `conteudo_bruto` text
- `motivo` varchar(500)
- `criado_em` timestamptz
- unique `(job_instance_id, numero_linha)`

### `importacao`

Uma linha por `JobInstance`:

- `job_instance_id` PK
- `ultima_execucao_id`
- `arquivo`
- `total_tentativas` bigint
- `total_duplicados` bigint
- `iniciada_em`, `atualizada_em`

Os contadores são incrementados **na mesma transação do chunk**, pelo writer. Assim, um chunk
que falha e sofre rollback não deixa contadores órfãos, e um restart continua a contagem a
partir do último chunk confirmado.

### `relatorio_conciliacao`

Uma linha por execução concluída do step de relatório:

- `job_instance_id`, `job_execution_id` (unique), `arquivo`
- `total_lido`, `total_gravado`, `total_rejeitado`, `total_duplicado`
- `criado_em`

Invariante verificada: `total_lido = total_gravado + total_rejeitado + total_duplicado`.

## Decisões de projeto

### Reader e restart

`FlatFileItemReader` com `saveState=true` (padrão explicitado). O estado `read.count` é salvo no
`ExecutionContext` do step a cada chunk confirmado. Em caso de falha, o Spring Batch persiste o
último estado confirmado; ao reiniciar com os mesmos parâmetros identificadores, o reader avança
(`jumpToItem`) até o ponto confirmado e continua dali.

O arquivo é identificado pelo parâmetro `arquivo` (caminho absoluto normalizado). O parâmetro
`falharNaLinha` é **não identificador** (`identifying=false`): pode ser removido no restart sem
criar uma nova `JobInstance`. O parâmetro opcional `execucao` permite criar uma nova instância
para demonstrar a idempotência em uma reimportação.

### FieldSetMapper explícito

`TransacaoLineMapper` tokeniza a linha com `DelimitedLineTokenizer` e delega o mapeamento ao
`TransacaoFieldSetMapper`. Como o `FieldSet` do Spring Batch não expõe o número da linha, o
`LineMapper` anexa `numeroLinha` e `conteudoBruto` ao DTO `TransacaoCsv` depois do mapeamento.
Isso permite gravar a linha rejeitada com rastreabilidade completa.

### Validação versus parse

- **Parse:** estrutura inválida (quantidade de colunas, linha vazia, aspas etc.) gera
  `FlatFileParseException` no reader e é tratada pelo skip de leitura.
- **Validação:** campos obrigatórios vazios, valor não numérico, data inválida, categoria
  desconhecida e `id_externo` inválido geram `ValidacaoException` no processor e são tratados
  pelo skip de processamento.
- O limite de skip é configurável por `APP_BATCH_SKIP_LIMIT`; ao exceder, o job falha.

### Idempotência e contagem de duplicados

O insert usa:

```sql
INSERT INTO transacao (...) VALUES (...)
ON CONFLICT (id_externo) DO NOTHING
```

O writer estende `JdbcBatchItemWriter` e conta, após cada lote, quantas linhas foram realmente
inseridas para o conjunto de `numero_linha` do chunk. A diferença para o tamanho do chunk é o
número de duplicados. O motivo de não usar apenas `processUpdateCounts(int[])` é o
`reWriteBatchedInserts=true`: o driver PostgreSQL devolve `SUCCESS_NO_INFO`, sem distinguir
inserts de conflitos. A contagem por conjunto de linhas e a atualização de `importacao` ocorrem
na mesma transação do chunk, inclusive no modo paralelo.

### Relatório

O step 2 é um `Tasklet` com laço explícito. Ele:

1. valida o caminho do arquivo;
2. conta as linhas de dados do CSV (ignora o cabeçalho);
3. consulta `transacao` por `job_instance_id`;
4. consulta `linha_rejeitada` por `job_instance_id`;
5. consulta os contadores de `importacao`;
6. verifica a invariante de conciliação;
7. grava e loga o relatório.

O relatório é feito ao final do job, inclusive após restart, porque o step 2 só executa depois que
o step 1 termina com sucesso.

### Processamento paralelo opcional

Com `APP_BATCH_PARALELO=true`, o step 1 usa `SynchronizedItemStreamReader` e um
`ThreadPoolTaskExecutor` com `APP_BATCH_THREADS` threads. É uma demonstração de throughput, não o
modo recomendado para restart: o modo padrão (single-thread) é o que tem garantia de retomada
fina por chunk. O README registra essa limitação.

### REST

`GET /api/execucoes` lista as execuções recentes; `GET /api/execucoes/{id}` detalha uma execução;
`GET /api/relatorios` lista as conciliações. Os endpoints apenas consultam o `JobExplorer` e o
banco, sem disparar jobs nem conter regra de negócio. O campo `lidos` soma leituras confirmadas e
skips de leitura; `gravados` consulta as transações efetivamente persistidas para a execução, não
as tentativas de escrita que conflitaram.

### Métricas

- Métricas nativas do Spring Batch (`spring.batch.*`) via Micrometer.
- Contadores de aplicação `batch.itens.lidos`, `batch.itens.gravados` e `batch.itens.pulados`,
  registrados por um listener de observabilidade ao final de cada step.

## Tratamento de erros

| Situação | Tratamento |
|---|---|
| Linha com estrutura inválida | skip de leitura + `linha_rejeitada` |
| Campo obrigatório vazio | `ValidacaoException` + skip de processamento + `linha_rejeitada` |
| Valor não numérico | `ValidacaoException` + skip de processamento + `linha_rejeitada` |
| Data inválida | `ValidacaoException` + skip de processamento + `linha_rejeitada` |
| Categoria desconhecida | `ValidacaoException` + skip de processamento + `linha_rejeitada` |
| `id_externo` duplicado | `ON CONFLICT DO NOTHING`, contabilizado como duplicado |
| Limite de skip excedido | job falha; restart disponível |
| Falha simulada | exceção não pulável; job falha; restart retoma do último chunk |

## Testes

- Unitários do processor (sem contexto Spring).
- Integração com Testcontainers/PostgreSQL:
  - job completo com linhas válidas e inválidas;
  - motivos corretos em `linha_rejeitada`;
  - restart após falha, sem reprocessar o chunk confirmado e sem duplicar;
  - idempotência em reimportação;
  - relatório de conciliação;
  - endpoint REST de status.

## Estrutura de pacotes

```text
com.exemplo.importacaofinanceira
├── SpringBatchDemoApplication
├── batch
│   ├── ImportacaoJobConfig
│   ├── ImportacaoJobRunner
│   ├── reader
│   ├── processor
│   ├── writer
│   ├── tasklet
│   └── listener
├── dominio
├── gerador
├── api
└── config
```
