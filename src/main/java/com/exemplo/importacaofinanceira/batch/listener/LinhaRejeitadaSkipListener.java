package com.exemplo.importacaofinanceira.batch.listener;

import com.exemplo.importacaofinanceira.dominio.Transacao;
import com.exemplo.importacaofinanceira.dominio.TransacaoCsv;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Persiste cada linha pulada na tabela {@code linha_rejeitada}.
 *
 * <p>Este listener apenas materializa o evento de skip; a decisão do que é válido ou inválido
 * permanece no processor e a política de limite permanece no step.</p>
 */
public class LinhaRejeitadaSkipListener implements SkipListener<TransacaoCsv, Transacao> {

    private static final String SQL_INSERT = """
            INSERT INTO linha_rejeitada
                (job_instance_id, job_execution_id, numero_linha, conteudo_bruto, motivo)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (job_instance_id, numero_linha) DO NOTHING
            """;

    private final JdbcTemplate jdbcTemplate;
    private final long jobInstanceId;
    private final long jobExecutionId;

    public LinhaRejeitadaSkipListener(JdbcTemplate jdbcTemplate, long jobInstanceId, long jobExecutionId) {
        this.jdbcTemplate = jdbcTemplate;
        this.jobInstanceId = jobInstanceId;
        this.jobExecutionId = jobExecutionId;
    }

    @Override
    public void onSkipInRead(Throwable erro) {
        // Erros de parse trazem linha e conteúdo bruto na própria exceção do Spring Batch.
        if (erro instanceof FlatFileParseException parse) {
            registrar(Long.valueOf(parse.getLineNumber()), parse.getInput(), MotivoRejeicao.descrever(erro));
            return;
        }

        // Falhas de leitura sem linha associada ainda são registradas.
        registrar(null, null, MotivoRejeicao.descrever(erro));
    }

    @Override
    public void onSkipInProcess(TransacaoCsv item, Throwable erro) {
        // A validação manteve o número da linha e o conteúdo original no DTO.
        registrar(item.numeroLinha(), item.conteudoBruto(), MotivoRejeicao.descrever(erro));
    }

    @Override
    public void onSkipInWrite(Transacao item, Throwable erro) {
        // Falhas de escrita não devem ocorrer no fluxo normal, mas a linha é preservada.
        registrar(item.numeroLinha(), null, MotivoRejeicao.descrever(erro));
    }

    private void registrar(Long numeroLinha, String conteudoBruto, String motivo) {
        // ON CONFLICT torna a gravação idempotente em caso de reprocessamento do mesmo chunk.
        jdbcTemplate.update(
                SQL_INSERT,
                jobInstanceId,
                jobExecutionId,
                numeroLinha,
                conteudoBruto,
                motivo);
    }
}
