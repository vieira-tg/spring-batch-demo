package com.exemplo.importacaofinanceira.batch.writer;

import com.exemplo.importacaofinanceira.dominio.Transacao;
import org.springframework.batch.item.database.JdbcBatchItemWriter;

/**
 * Extensão do {@link JdbcBatchItemWriter} que contabiliza tentativas e conflitos de idempotência.
 *
 * <p>O Spring Batch 5.1+ expõe {@link #processUpdateCounts(int[])} como ponto de extensão oficial.
 * Um retorno 0 significa que o {@code ON CONFLICT (id_externo) DO NOTHING} não inseriu a linha,
 * ou seja, a transação já existia. A atualização de contadores ocorre na mesma transação do chunk,
 * garantindo que rollback e restart mantenham os números coerentes.</p>
 */
public class ContabilizandoJdbcBatchItemWriter extends JdbcBatchItemWriter<Transacao> {

    private static final String SQL_ATUALIZA_CONTADORES = """
            UPDATE importacao
               SET total_tentativas = total_tentativas + ?,
                   total_duplicados = total_duplicados + ?,
                   ultima_execucao_id = ?,
                   atualizada_em = now()
             WHERE job_instance_id = ?
            """;

    private final long jobInstanceId;
    private final long jobExecutionId;

    public ContabilizandoJdbcBatchItemWriter(long jobInstanceId, long jobExecutionId) {
        this.jobInstanceId = jobInstanceId;
        this.jobExecutionId = jobExecutionId;
    }

    @Override
    protected void processUpdateCounts(int[] updateCounts) {
        // Conta quantos itens do chunk conflitaram com um id_externo já existente.
        int duplicados = 0;
        for (int i = 0; i < updateCounts.length; i++) {
            // O PostgreSQL/JDBC retorna 0 quando o ON CONFLICT não inseriu a linha.
            if (updateCounts[i] == 0) {
                duplicados++;
            }
        }

        // Persiste os contadores na mesma transação do chunk; rollback desfaz ambos.
        namedParameterJdbcTemplate.getJdbcOperations().update(
                SQL_ATUALIZA_CONTADORES,
                updateCounts.length,
                duplicados,
                jobExecutionId,
                jobInstanceId);
    }
}
