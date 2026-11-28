package com.exemplo.importacaofinanceira.batch.tasklet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Gera o relatório de conciliação ao final do job.
 *
 * <p>Toda a regra está no tasklet, com laço explícito e comentários por etapa. Os números
 * são lidos das tabelas já persistidas, portanto o relatório continua correto após restart.</p>
 */
public class RelatorioConciliacaoTasklet implements Tasklet {

    private static final Logger LOG = LoggerFactory.getLogger(RelatorioConciliacaoTasklet.class);

    private static final String SQL_GRAVADOS = "SELECT count(*) FROM transacao WHERE job_instance_id = ?";
    private static final String SQL_REJEITADOS = "SELECT count(*) FROM linha_rejeitada WHERE job_instance_id = ?";
    private static final String SQL_DUPLICADOS = "SELECT total_duplicados FROM importacao WHERE job_instance_id = ?";
    private static final String SQL_UPSERT_RELATORIO = """
            INSERT INTO relatorio_conciliacao
                (job_instance_id, job_execution_id, arquivo,
                 total_lido, total_gravado, total_rejeitado, total_duplicado)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (job_execution_id) DO UPDATE
               SET total_lido = EXCLUDED.total_lido,
                   total_gravado = EXCLUDED.total_gravado,
                   total_rejeitado = EXCLUDED.total_rejeitado,
                   total_duplicado = EXCLUDED.total_duplicado,
                   criado_em = now()
            """;

    private final JdbcTemplate jdbcTemplate;
    private final Path arquivo;
    private final long jobInstanceId;
    private final long jobExecutionId;

    public RelatorioConciliacaoTasklet(JdbcTemplate jdbcTemplate, Path arquivo,
                                       long jobInstanceId, long jobExecutionId) {
        this.jdbcTemplate = jdbcTemplate;
        this.arquivo = arquivo;
        this.jobInstanceId = jobInstanceId;
        this.jobExecutionId = jobExecutionId;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws IOException {
        // 1. Conta as linhas de dados do arquivo, ignorando o cabeçalho.
        long totalLido;
        try (BufferedReader leitor = Files.newBufferedReader(arquivo, StandardCharsets.UTF_8)) {
            totalLido = 0;
            boolean cabecalho = true;
            for (;;) {
                String linha = leitor.readLine();
                if (linha == null) {
                    break;
                }
                if (cabecalho) {
                    // A primeira linha é o cabeçalho e não representa uma transação.
                    cabecalho = false;
                    continue;
                }
                totalLido++;
            }
        }

        // 2. Consulta as transações efetivamente gravadas para esta instância do job.
        Long gravados = jdbcTemplate.queryForObject(SQL_GRAVADOS, Long.class, jobInstanceId);

        // 3. Consulta as linhas que foram puladas e persistidas na tabela de rejeições.
        Long rejeitados = jdbcTemplate.queryForObject(SQL_REJEITADOS, Long.class, jobInstanceId);

        // 4. Consulta os conflitos de idempotência contabilizados dentro dos chunks.
        Long duplicados = jdbcTemplate.queryForObject(SQL_DUPLICADOS, Long.class, jobInstanceId);

        long totalGravado = gravados == null ? 0L : gravados;
        long totalRejeitado = rejeitados == null ? 0L : rejeitados;
        long totalDuplicado = duplicados == null ? 0L : duplicados;

        // 5. Confere a invariante: cada linha lida foi gravada, rejeitada ou reconhecida como duplicada.
        long conciliado = totalGravado + totalRejeitado + totalDuplicado;
        if (conciliado != totalLido) {
            LOG.warn("Divergência na conciliação: lido={}, gravado+rejeitado+duplicado={}",
                    totalLido, conciliado);
        }

        // 6. Grava o relatório de forma idempotente, permitindo retry do step de relatório.
        jdbcTemplate.update(SQL_UPSERT_RELATORIO,
                jobInstanceId,
                jobExecutionId,
                arquivo.toString(),
                totalLido,
                totalGravado,
                totalRejeitado,
                totalDuplicado);

        // 7. Loga o resumo final para facilitar a demonstração e o diagnóstico.
        LOG.info("Relatório de conciliação: arquivo={}, lido={}, gravado={}, rejeitado={}, duplicado={}",
                arquivo, totalLido, totalGravado, totalRejeitado, totalDuplicado);

        // 8. Contribui com uma mensagem resumida no exit status do step.
        contribution.setExitStatus(new org.springframework.batch.core.ExitStatus(
                "CONCLUIDO",
                "lido=" + totalLido + ",gravado=" + totalGravado
                        + ",rejeitado=" + totalRejeitado + ",duplicado=" + totalDuplicado));

        return RepeatStatus.FINISHED;
    }
}
