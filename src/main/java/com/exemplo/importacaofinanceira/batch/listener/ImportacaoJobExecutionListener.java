package com.exemplo.importacaofinanceira.batch.listener;

import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Garante a existência da linha de controle da importação antes do primeiro chunk.
 *
 * <p>É plumbing de persistência, não regra de negócio: cria ou atualiza a linha
 * {@code importacao} correspondente ao {@code JobInstance}. O {@code ON CONFLICT} mantém
 * a operação idempotente em restarts.</p>
 */
public class ImportacaoJobExecutionListener implements JobExecutionListener {

    private static final String SQL_UPSERT = """
            INSERT INTO importacao
                (job_instance_id, ultima_execucao_id, arquivo)
            VALUES (?, ?, ?)
            ON CONFLICT (job_instance_id) DO UPDATE
               SET ultima_execucao_id = EXCLUDED.ultima_execucao_id,
                   arquivo = EXCLUDED.arquivo,
                   atualizada_em = now()
            """;

    private final JdbcTemplate jdbcTemplate;

    public ImportacaoJobExecutionListener(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void beforeJob(JobExecution jobExecution) {
        // Recupera os dados técnicos necessários para identificar a importação.
        long jobInstanceId = jobExecution.getJobInstance().getInstanceId();
        long jobExecutionId = jobExecution.getId();
        String arquivo = jobExecution.getJobParameters().getString("arquivo");

        // Cria a linha na primeira execução e atualiza a execução corrente nos restarts.
        jdbcTemplate.update(SQL_UPSERT, jobInstanceId, jobExecutionId, arquivo);
    }
}
