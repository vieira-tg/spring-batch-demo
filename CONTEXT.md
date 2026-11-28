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
distribuídos de forma determinística (seed fixa).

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
- Implementação, testes, Docker, CI e README em andamento (ver `CURRENT_TASK.md`).

## Máquina de referência dos benchmarks

- Windows 10, Intel Core i5-9400 (6 núcleos físicos), 16 GB de RAM.
- Docker Desktop com engine Linux.
- JDK 21.0.2.
- Os tempos do README são medições reais desta máquina, não valores teóricos.
