-- Indice composto para a contagem de linhas gravadas por execucao e conjunto de linhas.
-- O writer usa os numeros de linha do chunk para contabilizar duplicidades com
-- reWriteBatchedInserts e no modo paralelo.

CREATE INDEX ix_transacao_execucao_linha
    ON transacao (job_execution_id, numero_linha);
