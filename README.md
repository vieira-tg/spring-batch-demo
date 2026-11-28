# spring-batch-demo

> **English summary:** A portfolio-grade demonstration of large CSV ingestion with Spring Batch 5
> on Java 21. It uses chunk-oriented processing, an explicit `FieldSetMapper`, skip policies with a
> persisted rejection table, idempotent inserts (`ON CONFLICT DO NOTHING`), PostgreSQL-backed job
> repository, restart from the last committed chunk, a reconciliation report, Micrometer metrics,
> Testcontainers integration tests, and Docker Compose.

[![CI](https://github.com/vieira-tg/spring-batch-demo/actions/workflows/ci.yml/badge.svg)](https://github.com/vieira-tg/spring-batch-demo/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 3.5.16](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?logo=springboot&logoColor=white)
![License MIT](https://img.shields.io/badge/license-MIT-blue.svg)

Demonstração de portfólio com domínio **100% fictício**: a fintech imaginária **Conta Clara**
recebe CSVs de transações financeiras de parceiros. O arquivo pode ter 100 mil ou 1 milhão de
linhas e chegar com valores inválidos, datas impossíveis, campos vazios e `id_externo` repetido.

O projeto mostra, de ponta a ponta, como importar apenas o que é válido, registrar cada rejeição
com o motivo, não duplicar transações, gerar um relatório de conciliação e **retomar do último
chunk confirmado** quando o job falha.

> Nenhum nome, conta, valor ou regra de negócio pertence a empresa ou cliente real.

---

## Sumário

- [O que é demonstrado](#o-que-é-demonstrado)
- [Arquitetura](#arquitetura)
- [Stack e versões](#stack-e-versões)
- [Formato do CSV](#formato-do-csv)
- [Como gerar os CSVs](#como-gerar-os-csvs)
- [Como rodar](#como-rodar)
- [Configurações](#configurações)
- [Resultados reais por tamanho de chunk](#resultados-reais-por-tamanho-de-chunk)
- [Como provar o restart](#como-provar-o-restart)
- [Idempotência e duplicidade](#idempotência-e-duplicidade)
- [API REST](#api-rest)
- [Métricas](#métricas)
- [Testes](#testes)
- [Estrutura do projeto](#estrutura-do-projeto)
- [Decisões de implementação](#decisões-de-implementação)
- [Limitações](#limitações)
- [Licença](#licença)

## O que é demonstrado

- `FlatFileItemReader` com `saveState=true`, cabeçalho ignorado e `FieldSetMapper` explícito.
- `ItemProcessor` com validação e normalização de todos os campos.
- `JdbcBatchItemWriter` com insert em lote e `ON CONFLICT (id_externo) DO NOTHING`.
- Skip de erros de **parse** e de **validação**, com limite configurável.
- Cada linha rejeitada é persistida em `linha_rejeitada` com número da linha, conteúdo bruto e motivo.
- JobRepository persistido no PostgreSQL e restart com os mesmos parâmetros identificadores.
- Segundo step de conciliação: lido, gravado, rejeitado e duplicado.
- Contadores de duplicidade atualizados **na mesma transação do chunk**.
- Execução single-thread e modo paralelo opcional para comparação.
- Disparo por linha de comando, API de consulta e métricas Micrometer.
- Testes de integração com PostgreSQL real via Testcontainers.

## Arquitetura

```mermaid
flowchart TD
    CLI[Linha de comando] --> RUNNER[ImportacaoJobRunner]
    RUNNER --> LAUNCHER[JobLauncher]
    LAUNCHER --> JOB[Job importarTransacoes]

    JOB --> STEP1[Step 1: importarTransacoes]

    STEP1 --> READER[FlatFileItemReader<br/>saveState=true]
    READER --> MAPPER[TransacaoLineMapper<br/>FieldSetMapper explícito]
    MAPPER --> PROCESSOR[TransacaoItemProcessor<br/>validação + normalização]

    PROCESSOR -->|válida| WRITER[JdbcBatchItemWriter<br/>INSERT ... ON CONFLICT]
    PROCESSOR -->|inválida| SKIP[SkipListener]
    READER -->|erro de parse| SKIP

    WRITER --> TX[(transacao)]
    WRITER --> IMP[(importacao<br/>contadores do chunk)]
    SKIP --> REJ[(linha_rejeitada)]

    STEP1 -->|falha não pulável| FAIL[Job FAILED]
    FAIL -->|restart com mesmos<br/>parâmetros identificadores| READER
    STEP1 -->|chunks confirmados| STEP2[Step 2: gerarRelatorioConciliacao]
    STEP2 --> REL[(relatorio_conciliacao)]

    JOB -. JobRepository .-> BATCH[(batch_* no PostgreSQL)]
    READER -. estado do reader .-> BATCH
```

O detalhe do restart:

```mermaid
sequenceDiagram
    autonumber
    participant CLI as CLI
    participant Job as Job
    participant Reader as FlatFileItemReader
    participant Writer as Writer
    participant DB as PostgreSQL

    CLI->>Job: --arquivo=transacoes-100k.csv --falharNaLinha=50002
    Job->>DB: cria JobInstance e JobExecution
    loop chunks confirmados
        Reader->>Reader: lê 1.000 linhas
        Job->>Writer: processa e grava o chunk
        Writer->>DB: INSERT ... ON CONFLICT
        Job->>DB: confirma chunk + estado do reader
    end
    Job-->>CLI: FAILED na linha simulada
    Note over DB: último chunk confirmado permanece gravado
    CLI->>Job: --arquivo=transacoes-100k.csv (sem --falharNaLinha)
    Job->>DB: recupera o mesmo JobInstance
    Reader->>Reader: jumpToItem(último chunk confirmado)
    Reader->>Writer: processa somente o restante
    Job->>DB: grava relatório de conciliação
    Job-->>CLI: COMPLETED
```

O parâmetro `falharNaLinha` é **não identificador**. Ele pode desaparecer no restart sem criar uma
nova `JobInstance`. Já `arquivo` e o opcional `execucao` identificam a importação.

## Stack e versões

Versões conferidas em **2026-11-28** no Maven Central e no BOM do Spring Boot:

| Componente | Versão |
|---|---|
| Java | 21 (LTS) |
| Maven | 3.9.11 (wrapper) |
| Spring Boot | 3.5.16 (última linha 3.x) |
| Spring Batch | 5.2.6 (gerenciada pelo Boot) |
| Spring Framework | 6.2.19 |
| Spring JDBC / JdbcTemplate | gerenciado pelo Boot |
| PostgreSQL | 17 (imagem `postgres:17-alpine`) |
| PostgreSQL JDBC | 42.7.11 |
| Flyway | 11.7.2 |
| Micrometer | 1.15.12 |
| Testcontainers | 1.21.4 |
| JUnit 5 | 5.12.2 |
| Docker Compose | formato atual, engine Linux |

O Spring Boot 3.5.16 é a última versão da linha 3.x. O projeto não usa JPA; se JPA for introduzido,
toda associação deve ser `FetchType.LAZY` (regra em `AI_RULES.md`).

## Formato do CSV

```csv
id_externo,conta,data,valor,categoria,descricao
TX100000-000000000001,ACC-000001,2025-01-01,10.00,TRANSPORTE,Compra ficticia 1
```

| Coluna | Regra |
|---|---|
| `id_externo` | único, 3 a 64 caracteres, letras/números/`_`/`-`; chave de idempotência |
| `conta` | obrigatória, até 32 caracteres |
| `data` | ISO `AAAA-MM-DD` |
| `valor` | decimal com ponto, convertido para 2 casas |
| `categoria` | `ALIMENTACAO`, `TRANSPORTE`, `MORADIA`, `LAZER`, `SAUDE`, `EDUCACAO`, `OUTROS` |
| `descricao` | opcional, até 255 caracteres, sem vírgulas no gerador |

O gerador inclui, de propósito, casos inválidos a cada bloco de 20 mil linhas:

| Linha de dados `i` | Caso |
|---|---|
| `i % 20000 == 5` | valor `ABC` (não numérico) |
| `i % 20000 == 6` | data `2025-02-30` (inválida) |
| `i % 20000 == 7` | `conta` vazia (obrigatório) |
| `i % 20000 == 8` | reutiliza o `id_externo` da linha `i - 4` (duplicado) |

Para 100 mil linhas: **15 inválidas + 5 duplicadas**. Para 1 milhão: **150 inválidas + 50
duplicadas**. O cabeçalho é a linha física 1; a linha de dados `i` é a linha física `i + 1`.

## Como gerar os CSVs

O gerador é um comando Java no mesmo jar, ativado pelo perfil `gerador`. Ele não precisa de banco.

### Com o jar empacotado

```bash
./mvnw -DskipTests package

java -jar target/spring-batch-demo-1.0.0.jar \
  --spring.profiles.active=gerador \
  --app.gerador.linhas=100000 \
  --app.gerador.saida=dados/transacoes-100k.csv

java -jar target/spring-batch-demo-1.0.0.jar \
  --spring.profiles.active=gerador \
  --app.gerador.linhas=1000000 \
  --app.gerador.saida=dados/transacoes-1m.csv
```

No PowerShell, troque `\` por crase (`` ` ``) ou use uma linha só.

### Com o script

```bash
sh scripts/gerar-csv.sh 100000 dados/transacoes-100k.csv
sh scripts/gerar-csv.sh 1000000 dados/transacoes-1m.csv
```

### Saída esperada

```text
CSV gerado: arquivo=.../dados/transacoes-100k.csv, linhas=100000, invalidas=15, duplicadas=5, seed=20261128
```

## Como rodar

### Opção 1: Docker Compose (recomendada para a definição de pronto)

Pré-requisitos: Docker Desktop/Engine com Compose.

```bash
cp .env.example .env
# Edite .env se quiser outra senha ou porta.
docker compose up --build
```

O que acontece:

1. O PostgreSQL sobe e fica saudável.
2. O entrypoint gera `dados/transacoes-100k.csv` e `dados/transacoes-1m.csv` se ainda não existirem.
3. A aplicação roda Flyway, executa o job no arquivo de 100 mil linhas e sobe a API em `:8080`.
4. O container continua ativo para consulta da API e métricas.

Para acompanhar apenas os logs da aplicação:

```bash
docker compose logs -f app
```

Para zerar banco e dados:

```bash
docker compose down -v
rm -f dados/*.csv
```

> O compose usa a senha de `.env`. Nenhum segredo real está no repositório.
>
> Em Linux, o container da aplicação roda com UID 10001 e o diretório `./dados` é um bind mount.
> Se o seu usuário não permitir escrita para esse UID, gere os CSVs no host antes
> (`sh scripts/gerar-csv.sh 100000 dados/transacoes-100k.csv`) ou ajuste as permissões do diretório.

### Opção 2: aplicação local

1. Suba somente o PostgreSQL:

```bash
cp .env.example .env
docker compose up -d postgres
```

2. Exporte as variáveis (PowerShell):

```powershell
$env:SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/spring_batch_demo"
$env:SPRING_DATASOURCE_USERNAME="spring_batch_demo"
$env:SPRING_DATASOURCE_PASSWORD="troque-esta-senha-local"
```

Em Bash:

```bash
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/spring_batch_demo
export SPRING_DATASOURCE_USERNAME=spring_batch_demo
export SPRING_DATASOURCE_PASSWORD=troque-esta-senha-local
```

3. Gere o CSV e execute o job:

```bash
./mvnw -DskipTests package
java -jar target/spring-batch-demo-1.0.0.jar \
  --arquivo=dados/transacoes-100k.csv \
  --spring.main.web-application-type=none
```

Sem `--spring.main.web-application-type=none`, a API sobe e o processo continua ativo depois do job.

O job também pode ser disparado pelo Maven:

```bash
./mvnw spring-boot:run \
  -Dspring-boot.run.arguments="--arquivo=dados/transacoes-100k.csv --spring.main.web-application-type=none"
```

## Configurações

### Parâmetros de linha de comando

| Parâmetro | Identificador? | Descrição |
|---|---|---|
| `--arquivo=<caminho>` | sim | CSV a importar; caminho normalizado para absoluto |
| `--execucao=<texto>` | sim | opcional; cria uma nova `JobInstance` para reimportar o mesmo arquivo |
| `--falharNaLinha=<n>` | **não** | linha física para simular falha; `0` ou omitido desabilita |

Sem `--arquivo`, a aplicação sobe apenas para API/métricas e não dispara job.

### Propriedades e variáveis de ambiente

| Propriedade | Variável | Padrão | Efeito |
|---|---|---|---|
| `app.batch.chunk-size` | `APP_BATCH_CHUNK_SIZE` | `1000` | tamanho do chunk/commit interval |
| `app.batch.skip-limit` | `APP_BATCH_SKIP_LIMIT` | `1000` | máximo de skips antes de falhar |
| `app.batch.paralelo` | `APP_BATCH_PARALELO` | `false` | ativa o step multi-thread opcional |
| `app.batch.threads` | `APP_BATCH_THREADS` | `4` | threads do executor no modo paralelo |
| `app.importacao.falhar-na-linha-padrao` | `APP_DEMO_FALHAR_NA_LINHA` | `0` | falha simulada quando não há parâmetro |
| `spring.datasource.url` | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/spring_batch_demo` | banco |
| `spring.datasource.password` | `SPRING_DATASOURCE_PASSWORD` | vazio | senha obrigatória no uso real |

Exemplo de chunk via propriedade:

```bash
APP_BATCH_CHUNK_SIZE=5000 java -jar target/spring-batch-demo-1.0.0.jar \
  --arquivo=dados/transacoes-1m.csv --spring.main.web-application-type=none
```

## Resultados reais por tamanho de chunk

Medição real, não estimativa. Ambiente:

- Windows 10, Intel Core i5-9400 (6 núcleos físicos), 16 GB de RAM.
- JDK 21.0.2; aplicação no Windows.
- PostgreSQL 14.24 no WSL2 (ext4), usado para isolar a medição do ruído de I/O do Docker Desktop.
- O Compose e os testes de integração usam PostgreSQL 17; o comportamento do Spring Batch é o mesmo.
- Banco limpo antes de cada execução; `reWriteBatchedInserts=true`.
- Tempo extraído de `batch_job_execution.start_time`/`end_time` (job inteiro, incluindo o step de
  relatório).

| Arquivo | Linhas | Chunk | Threads | Tempo do job | Vazão aproximada |
|---|---:|---:|---:|---:|---:|
| `transacoes-100k.csv` | 100.000 | 100 | 1 | **56,6 s** | 1.765 linhas/s |
| `transacoes-100k.csv` | 100.000 | 1.000 | 1 | **12,1 s** | 8.279 linhas/s |
| `transacoes-100k.csv` | 100.000 | 5.000 | 1 | **8,4 s** | 11.857 linhas/s |
| `transacoes-1m.csv` | 1.000.000 | 1.000 | 1 | **97,9 s** | 10.212 linhas/s |
| `transacoes-1m.csv` | 1.000.000 | 5.000 | 1 | **98,0 s** | 10.206 linhas/s |
| `transacoes-100k.csv` | 100.000 | 1.000 | 4 | **4,6 s** | 21.589 linhas/s |

Leitura dos números:

- No arquivo de 100 mil linhas, chunk 100 gera 1.000 commits e é **6,7x mais lento** que chunk
  5.000, que gera apenas 20. O custo de commit domina.
- No arquivo de 1 milhão, chunk 1.000 e 5.000 ficaram praticamente empatados: a partir de certo
  ponto, o custo de JDBC/banco/parse pesa mais que o número de commits.
- O modo paralelo com 4 threads reduziu o tempo de 12,1 s para 4,6 s no arquivo de 100 mil linhas.
- O Spring Batch emite um `WARN` ao detectar `TaskExecutor` com um reader `ItemStream`. É esperado
  neste modo demonstrativo; por isso o restart fino é validado no modo single-thread.
- Os tempos variam com a carga da máquina, antivírus e cache do sistema operacional. A tabela serve
  para comparar ordens de grandeza, não como benchmark absoluto de produção.

## Como provar o restart

O roteiro abaixo usa o CSV de 100 mil linhas e o chunk padrão de 1000. A falha é simulada na
**linha física 50002**, que é a primeira linha de dados do 51º chunk. O 50º chunk termina na linha
física 50001 e fica confirmado.

### 1. Comece com banco limpo

Com o PostgreSQL do compose:

```bash
docker compose down -v
docker compose up -d postgres
```

Ou, se estiver usando um banco local, apague as tabelas de domínio e de batch. Em um ambiente de
demonstração, a forma mais simples é recriar o banco/volume.

### 2. Gere o CSV

```bash
sh scripts/gerar-csv.sh 100000 dados/transacoes-100k.csv
```

### 3. Primeira execução, com falha simulada

```bash
java -jar target/spring-batch-demo-1.0.0.jar \
  --arquivo=dados/transacoes-100k.csv \
  --falharNaLinha=50002 \
  --spring.main.web-application-type=none
```

Resultado esperado: o job termina **FAILED**, o step de relatório não roda e os logs mostram
`Falha simulada na linha 50002`.

Confira o que foi confirmado:

```bash
docker compose exec postgres psql -U spring_batch_demo -d spring_batch_demo -c "
SELECT job_instance_id, job_execution_id, status
  FROM batch_job_execution ORDER BY job_execution_id;
"
```

O primeiro chunk falho não foi gravado. A tabela `transacao` deve ter as linhas dos chunks
anteriores, sem duplicatas.

### 4. Segunda execução, sem a falha

Use exatamente o mesmo `--arquivo` e **não** passe `--falharNaLinha`:

```bash
java -jar target/spring-batch-demo-1.0.0.jar \
  --arquivo=dados/transacoes-100k.csv \
  --spring.main.web-application-type=none
```

O Spring Batch encontra a mesma `JobInstance` (o parâmetro de falha não é identificador) e reinicia.

Confira:

```bash
docker compose exec postgres psql -U spring_batch_demo -d spring_batch_demo -c "
SELECT step_execution_id, job_execution_id, step_name, status, read_count, write_count
  FROM batch_step_execution ORDER BY step_execution_id;
"
```

Na segunda execução do step `importarTransacoes`, `read_count` deve ser **50.000**, e não 100.000:
as 50 mil linhas já confirmadas não são lidas novamente. O total de transações deve ser
**99.980**, com **15 rejeitadas** e **5 duplicadas**:

```bash
docker compose exec postgres psql -U spring_batch_demo -d spring_batch_demo -c "
SELECT count(*) AS transacoes,
       count(DISTINCT id_externo) AS distintos
  FROM transacao;

SELECT numero_linha, motivo FROM linha_rejeitada ORDER BY numero_linha;

SELECT total_lido, total_gravado, total_rejeitado, total_duplicado
  FROM relatorio_conciliacao;
"
```

O teste automatizado `deveRetomarDoUltimoChunkConfirmadoSemReprocessarNemDuplicar` prova o mesmo
comportamento em um arquivo pequeno: falha no terceiro chunk, restart lê apenas as 10 linhas do
chunk falho, grava 30 linhas distintas e gera relatório `30/30/0/0`.

## Idempotência e duplicidade

O insert usa:

```sql
INSERT INTO transacao (...)
VALUES (...)
ON CONFLICT (id_externo) DO NOTHING
```

O writer estende `JdbcBatchItemWriter`. Depois de cada lote, ele conta quantas linhas foram
efetivamente inseridas na execução para o **conjunto de números de linha do chunk** e atualiza
`importacao` na mesma transação. A diferença entre o tamanho do chunk e os inserts é o número de
duplicados. Para funcionar também no modo paralelo, a contagem usa o **conjunto de números de
linha do chunk**, não um intervalo: chunks processados fora de ordem não se sobrepõem.

Assim:

- reexecutar um chunk não duplica dados;
- reimportar o mesmo arquivo em uma nova `JobInstance` não duplica dados;
- o relatório mostra quantas linhas eram duplicadas.

Para demonstrar uma reimportação depois de um job concluído, informe uma nova execução:

```bash
java -jar target/spring-batch-demo-1.0.0.jar \
  --arquivo=dados/transacoes-100k.csv \
  --execucao=2 \
  --spring.main.web-application-type=none
```

Resultado esperado para o arquivo de 100 mil linhas: `total_gravado=0`, `total_rejeitado=15`,
`total_duplicado=99.985` e `total_lido=100.000`. A tabela `transacao` continua com 99.980 linhas.

## API REST

A API só consulta dados persistidos; não dispara jobs.

| Método | Caminho | Descrição |
|---|---|---|
| `GET` | `/api/execucoes?limite=20` | últimas execuções com status, parâmetros e contadores |
| `GET` | `/api/execucoes/{id}` | detalhe da execução e seus steps |
| `GET` | `/api/relatorios?limite=20` | relatórios de conciliação |

```bash
curl http://localhost:8080/api/execucoes
curl http://localhost:8080/api/execucoes/1
curl http://localhost:8080/api/relatorios
```

No PowerShell:

```powershell
Invoke-RestMethod http://localhost:8080/api/execucoes | ConvertTo-Json -Depth 5
```

Exemplo de resposta resumida:

```json
[
  {
    "id": 1,
    "job": "importarTransacoes",
    "instanciaId": 1,
    "status": "COMPLETED",
    "exitCode": "CONCLUIDO",
    "lidos": 100000,
    "gravados": 99980,
    "pulados": 15,
    "parametros": "arquivo=/dados/transacoes-100k.csv"
  }
]
```

`lidos` inclui leituras confirmadas e skips de leitura; `gravados` conta as transações efetivamente
persistidas para aquela execução, não tentativas que conflitaram.

## Métricas

Com Actuator e Micrometer:

- `GET /actuator/health`
- `GET /actuator/metrics`
- `GET /actuator/metrics/batch.itens.lidos`
- `GET /actuator/prometheus`

Contadores de aplicação:

| Métrica | Significado |
|---|---|
| `batch.itens.lidos` | linhas consumidas do CSV, incluindo skips de leitura |
| `batch.itens.gravados` | transações efetivamente inseridas na execução |
| `batch.itens.pulados` | linhas puladas por parse, processamento ou escrita |

O Spring Batch também publica métricas nativas em `spring.batch.*`, como duração de job e step.
O medidor `spring.batch.job.active` é filtrado por um `MeterFilter` para evitar uma colisão de tags
do registry Prometheus; as demais métricas nativas permanecem disponíveis.

```bash
curl http://localhost:8080/actuator/prometheus | grep batch_itens
```

## Testes

```bash
./mvnw verify
```

A suíte usa **Testcontainers** com PostgreSQL 17 real e cobre:

1. **Job completo** com linhas válidas, valor inválido, data inválida, campo obrigatório vazio,
   categoria inválida, linha estruturalmente inválida e `id_externo` duplicado.
2. **Skip** com gravação dos motivos corretos em `linha_rejeitada`.
3. **Restart** após falha simulada, provando que o segundo step lê apenas o chunk que falhou e não
   duplica nem reprocessa o que já foi confirmado.
4. **Idempotência** em reimportação do mesmo arquivo em outra `JobInstance`.
5. **Relatório** de conciliação com a invariante `lido = gravado + rejeitado + duplicado`.
6. **API REST** de execuções, detalhe e relatórios.
7. **Unitários** do processor: normalização, campos vazios, valor, data, categoria, id, descrição e
   falha simulada.
8. **Unitários** do gerador: determinismo, cabeçalho, inválidos e duplicados.

Resultado local: **14 testes, 0 falhas** (9 unitários do processor + 2 do gerador + 3 de integração).
Os testes de integração exigem Docker ativo (`docker info`); o Testcontainers sobe o PostgreSQL
17 automaticamente.

## Estrutura do projeto

```text
.
├── .github/workflows/ci.yml
├── AI_RULES.md
├── ARCHITECTURE.md
├── CONTEXT.md
├── CURRENT_TASK.md
├── Dockerfile
├── docker-compose.yml
├── dados/
├── scripts/
│   ├── entrypoint.sh
│   └── gerar-csv.sh
├── src/main/java/com/exemplo/importacaofinanceira/
│   ├── api/                  # consulta de execuções e relatórios
│   ├── batch/
│   │   ├── ImportacaoJobConfig.java
│   │   ├── ImportacaoJobRunner.java
│   │   ├── listener/         # skip, importação e métricas
│   │   ├── processor/        # validação e normalização
│   │   ├── reader/           # LineMapper + FieldSetMapper
│   │   ├── tasklet/          # conciliação
│   │   └── writer/           # JdbcBatchItemWriter + contadores
│   ├── config/
│   ├── dominio/
│   └── gerador/
├── src/main/resources/
│   ├── application.yml
│   ├── application-gerador.yml
│   └── db/migration/         # Flyway: domínio + schema do Spring Batch
└── src/test/                 # unitários + integração Testcontainers
```

## Decisões de implementação

### Por que o número da linha fica no DTO?

O `FieldSet` do Spring Batch não expõe a linha física. O `TransacaoLineMapper` tokeniza, delega ao
`TransacaoFieldSetMapper` explícito e anexa `numeroLinha` e `conteudoBruto` ao DTO. Isso permite que
o skip de processamento grave uma rejeição rastreável sem usar estado global ou `ThreadLocal`.

### Por que o reader é serializado no modo paralelo?

`FlatFileItemReader` não é thread-safe. O modo opcional envolve o reader em
`SynchronizedItemStreamReader`; o writer e o listener de skip são seguros para uso concorrente.
O modo paralelo é para comparação de throughput. O restart fino por chunk é demonstrado no modo
padrão, single-thread.

### Por que os contadores ficam em `importacao`?

O relatório precisa sobreviver a restart. `total_tentativas` e `total_duplicados` são atualizados
pelo writer na mesma transação do chunk; um chunk que falha e sofre rollback não deixa contadores
adiantados. `total_gravado` e `total_rejeitado` são consultados diretamente nas tabelas.

### Por que o relatório conta linhas do arquivo?

O `read_count` do Spring Batch é por execução. Em um restart, ele cobre apenas o restante. Para o
total lido da importação inteira, o tasklet conta as linhas de dados do arquivo e combina com os
dados persistidos por `job_instance_id`.

## Limitações

- A API não tem autenticação: é uma demonstração local.
- O arquivo precisa manter o mesmo conteúdo entre falha e restart; o reader retoma por posição.
- O modo paralelo não é o recomendado para restart; use o modo single-thread para essa garantia.
- A fila de importações concorrentes não é gerenciada; o JobLauncher é síncrono e uma importação
  por vez é o cenário demonstrativo.
- O CSV usa vírgula como delimitador e ponto como separador decimal.

## Licença

[MIT](LICENSE) © 2026 Tiago Gonçalves Vieira
