package com.exemplo.importacaofinanceira.batch.writer;

import com.exemplo.importacaofinanceira.dominio.Transacao;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.database.JdbcBatchItemWriter;

import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Extensão do {@link JdbcBatchItemWriter} que contabiliza tentativas e conflitos de idempotência.
 *
 * <p>O driver PostgreSQL pode retornar {@code SUCCESS_NO_INFO} quando
 * {@code reWriteBatchedInserts=true}, o que impede distinguir inserts de conflitos apenas pelos
 * update counts. Por isso, após cada chunk, o writer conta as linhas efetivamente persistidas
 * para a execução usando o conjunto de números de linha do próprio chunk. Essa consulta participa
 * da mesma transação do insert, mantendo contadores e rollback coerentes, e funciona também no
 * modo paralelo, no qual os chunks podem ser processados fora de ordem.</p>
 */
public class ContabilizandoJdbcBatchItemWriter extends JdbcBatchItemWriter<Transacao> {

    private static final String SQL_CONTA_INSERIDOS = """
            SELECT count(*)
              FROM transacao
             WHERE job_execution_id = ?
               AND numero_linha = ANY (?)
            """;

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
    public void write(Chunk<? extends Transacao> chunk) throws Exception {
        // Um chunk vazio não deve gerar contadores nem consulta de linhas.
        if (chunk.isEmpty()) {
            return;
        }

        // Deixa o JdbcBatchItemWriter executar o INSERT ... ON CONFLICT em lote.
        super.write(chunk);

        // Coleta os números de linha deste chunk, que são únicos mesmo em execução paralela.
        Long[] numerosLinha = new Long[chunk.size()];
        int indice = 0;
        for (Transacao transacao : chunk) {
            numerosLinha[indice] = transacao.numeroLinha();
            indice++;
        }

        // Conta apenas as linhas inseridas nesta execução e pertencentes a este chunk.
        Long inseridos = namedParameterJdbcTemplate.getJdbcOperations().execute(
                (Connection conexao) -> contarInseridos(conexao, numerosLinha));
        long totalInserido = inseridos == null ? 0L : inseridos;

        // Tudo o que foi tentado e não foi inserido é conflito de id_externo.
        long duplicados = chunk.size() - totalInserido;

        // Persiste os contadores na mesma transação do chunk; rollback desfaz ambos.
        namedParameterJdbcTemplate.getJdbcOperations().update(
                SQL_ATUALIZA_CONTADORES,
                chunk.size(),
                duplicados,
                jobExecutionId,
                jobInstanceId);
    }

    private long contarInseridos(Connection conexao, Long[] numerosLinha) throws SQLException {
        // Cria um array SQL explícito para evitar SQL gigante com um placeholder por linha.
        Array array = conexao.createArrayOf("bigint", numerosLinha);
        try (PreparedStatement consulta = conexao.prepareStatement(SQL_CONTA_INSERIDOS)) {
            // O primeiro parâmetro identifica a execução; o segundo é o conjunto de linhas.
            consulta.setLong(1, jobExecutionId);
            consulta.setArray(2, array);
            try (ResultSet resultado = consulta.executeQuery()) {
                // A consulta de count sempre retorna uma linha.
                resultado.next();
                return resultado.getLong(1);
            }
        } finally {
            // Libera o array temporário no driver.
            array.free();
        }
    }
}
