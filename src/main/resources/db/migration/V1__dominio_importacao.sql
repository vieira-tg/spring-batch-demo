-- Tabelas de dominio da importacao de transacoes ficticias.
-- O schema do JobRepository e criado na migracao V2.

CREATE TABLE transacao (
    id                BIGSERIAL    PRIMARY KEY,
    id_externo        VARCHAR(64)  NOT NULL,
    conta             VARCHAR(32)  NOT NULL,
    data              DATE         NOT NULL,
    valor             NUMERIC(15,2) NOT NULL,
    categoria         VARCHAR(32)  NOT NULL,
    descricao         VARCHAR(255),
    numero_linha      BIGINT       NOT NULL,
    job_instance_id   BIGINT       NOT NULL,
    job_execution_id  BIGINT       NOT NULL,
    criado_em         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_transacao_id_externo UNIQUE (id_externo)
);

COMMENT ON TABLE transacao IS 'Transacoes financeiras ficticias importadas de CSV.';
COMMENT ON COLUMN transacao.id_externo IS 'Chave de idempotencia da origem; evita duplicidade em reexecucoes.';

CREATE INDEX ix_transacao_job_instance ON transacao (job_instance_id);
CREATE INDEX ix_transacao_job_execution ON transacao (job_execution_id);

CREATE TABLE linha_rejeitada (
    id                BIGSERIAL    PRIMARY KEY,
    job_instance_id   BIGINT       NOT NULL,
    job_execution_id  BIGINT       NOT NULL,
    numero_linha      BIGINT,
    conteudo_bruto    TEXT,
    motivo            VARCHAR(500) NOT NULL,
    criado_em         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_linha_rejeitada_instancia_linha UNIQUE (job_instance_id, numero_linha)
);

COMMENT ON TABLE linha_rejeitada IS 'Linhas descartadas pelo skip, com rastreabilidade.';

CREATE INDEX ix_linha_rejeitada_job_instance ON linha_rejeitada (job_instance_id);

CREATE TABLE importacao (
    job_instance_id    BIGINT       PRIMARY KEY,
    ultima_execucao_id BIGINT       NOT NULL,
    arquivo            TEXT         NOT NULL,
    total_tentativas   BIGINT       NOT NULL DEFAULT 0,
    total_duplicados   BIGINT       NOT NULL DEFAULT 0,
    iniciada_em        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    atualizada_em      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE importacao IS 'Contadores transacionais de uma importacao (JobInstance).';
COMMENT ON COLUMN importacao.total_tentativas IS 'Itens aceitos enviados ao writer em chunks confirmados.';
COMMENT ON COLUMN importacao.total_duplicados IS 'Itens aceitos que conflitaram com id_externo existente.';

CREATE TABLE relatorio_conciliacao (
    id                BIGSERIAL    PRIMARY KEY,
    job_instance_id   BIGINT       NOT NULL,
    job_execution_id  BIGINT       NOT NULL,
    arquivo           TEXT         NOT NULL,
    total_lido        BIGINT       NOT NULL,
    total_gravado     BIGINT       NOT NULL,
    total_rejeitado   BIGINT       NOT NULL,
    total_duplicado   BIGINT       NOT NULL,
    criado_em         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_relatorio_job_execution UNIQUE (job_execution_id)
);

COMMENT ON TABLE relatorio_conciliacao IS 'Resultado final da conciliacao de cada importacao concluida.';
