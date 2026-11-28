# AI_RULES.md

Regras permanentes para qualquer pessoa (ou agente de IA) que evoluir este repositório.

## Contexto do projeto

- Repositório público de portfólio, com domínio **100% fictício e genérico**.
- É proibido inserir nomes, dados, regras de negócio, URLs internas ou trechos de código de empresas ou clientes reais.
- Todos os dados de exemplo são inventados e não representam pessoas, contas ou transações reais.

## Idioma e documentação

- Código, comentários, Javadoc, mensagens de erro, logs de negócio e documentação em **português do Brasil**.
- O `README.md` começa com um parágrafo de resumo em inglês e continua em português.
- Nomes de classes, métodos e tabelas podem usar português ou inglês, desde que o padrão do projeto seja respeitado.

## Regras de código

1. **JPA:** se JPA for introduzido, toda associação deve usar `FetchType.LAZY`. O projeto atual usa JDBC/JdbcTemplate e não usa JPA; a regra continua valendo para qualquer evolução.
2. **Regra de negócio com laço explícito:** validação, normalização, geração de CSV, conciliação e cálculos devem usar `for` explícito. Não usar `stream()`, `map()`, `filter()` ou `reduce()` em lógica de negócio.
3. **Comentário inline em cada passo:** cada etapa relevante da regra de negócio deve ter um comentário curto explicando o porquê ou o que está sendo verificado.
4. **Listeners sem regra de negócio:** `JobExecutionListener`, `StepExecutionListener`, `SkipListener` e similares só podem fazer observabilidade, plumbing de contexto ou persistência técnica do evento. Validação, decisão de negócio, cálculo de relatório e normalização pertencem ao `ItemProcessor`, `ItemWriter` ou `Tasklet`.
5. **Sem segredos:** senhas, tokens e credenciais vêm de variáveis de ambiente. O repositório contém apenas `.env.example` com valores de demonstração.
6. **Sem cadeias de streams em regra de negócio.** Coleções simples de DTO/mapeamento podem usar streams apenas quando não representarem regra de negócio.
7. **Transações:** operações de escrita em lote devem participar da transação do chunk. Contadores usados no relatório precisam ser atualizados na mesma transação da escrita.
8. **Idempotência:** inserts de transações e de linhas rejeitadas usam `ON CONFLICT DO NOTHING`; reexecuções não podem duplicar dados.
9. **Restart:** o reader mantém `saveState` ativo; o `JobRepository` é persistido no PostgreSQL; parâmetros que identificam o arquivo são identificadores do `JobInstance`. Parâmetros de demonstração, como a linha de falha, não podem mudar a identidade do job.
10. **Qualidade:** toda mudança deve compilar e passar em `./mvnw verify` antes do commit.

## Versões verificadas

Verificadas em **2026-11-28** no Maven Central e na documentação oficial:

| Componente | Versão | Origem |
|---|---|---|
| Java | 21 (LTS) | runtime local `21.0.2` |
| Maven | 3.9.11 | wrapper do projeto |
| Spring Boot | 3.5.16 | última versão da linha 3.x no Maven Central |
| Spring Batch | 5.2.6 | gerenciada pelo Spring Boot 3.5.16 |
| Spring Framework | 6.2.19 | gerenciada pelo Spring Boot 3.5.16 |
| Flyway | 11.7.2 | gerenciada pelo Spring Boot 3.5.16 |
| PostgreSQL JDBC | 42.7.11 | gerenciada pelo Spring Boot 3.5.16 |
| Testcontainers | 1.21.4 | gerenciada pelo Spring Boot 3.5.16 |
| Micrometer | 1.15.12 | gerenciada pelo Spring Boot 3.5.16 |
| PostgreSQL (imagem) | 17-alpine | imagem oficial usada em compose e testes |

Não atualizar versões de memória. Antes de subir a linha do Spring Boot, conferir o BOM em
`https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-dependencies/` e a matriz de
compatibilidade oficial.

## Git

- Commits pequenos e temáticos, em português, no padrão:
  `feat:`, `fix:`, `docs:`, `test:`, `ci:`, `chore:`.
- Não commitar `target/`, arquivos `.env`, CSVs gerados, dumps ou artefatos locais.
- Rodar build e testes ao final de cada etapa antes de commitar.
