package com.exemplo.importacaofinanceira.api;

import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameter;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Consulta execuções, steps e relatórios já persistidos. Não dispara jobs nem altera dados.
 */
@Service
@Profile("!gerador")
public class ConsultaExecucoesService {

    private static final String SQL_EXECUCOES = """
            SELECT je.job_execution_id,
                   ji.job_name,
                   ji.job_instance_id,
                   je.status,
                   je.exit_code,
                   je.create_time,
                   je.start_time,
                   je.end_time,
                   COALESCE(SUM(COALESCE(se.read_count, 0)
                              + COALESCE(se.read_skip_count, 0)), 0) AS lidos,
                   COALESCE((SELECT count(*)
                               FROM transacao t
                              WHERE t.job_execution_id = je.job_execution_id), 0) AS gravados,
                   COALESCE(SUM(COALESCE(se.read_skip_count, 0)
                              + COALESCE(se.process_skip_count, 0)
                              + COALESCE(se.write_skip_count, 0)), 0) AS pulados,
                   (SELECT string_agg(p.parameter_name || '=' || COALESCE(p.parameter_value, ''),
                                      ', ' ORDER BY p.parameter_name)
                      FROM batch_job_execution_params p
                     WHERE p.job_execution_id = je.job_execution_id) AS parametros
              FROM batch_job_execution je
              JOIN batch_job_instance ji ON ji.job_instance_id = je.job_instance_id
              LEFT JOIN batch_step_execution se ON se.job_execution_id = je.job_execution_id
             GROUP BY je.job_execution_id, ji.job_name, ji.job_instance_id, je.status,
                      je.exit_code, je.create_time, je.start_time, je.end_time
             ORDER BY je.job_execution_id DESC
             LIMIT ?
            """;

    private static final String SQL_RELATORIOS = """
            SELECT id, job_instance_id, job_execution_id, arquivo,
                   total_lido, total_gravado, total_rejeitado, total_duplicado, criado_em
              FROM relatorio_conciliacao
             ORDER BY id DESC
             LIMIT ?
            """;

    private final JdbcTemplate jdbcTemplate;
    private final JobExplorer jobExplorer;

    public ConsultaExecucoesService(JdbcTemplate jdbcTemplate, JobExplorer jobExplorer) {
        this.jdbcTemplate = jdbcTemplate;
        this.jobExplorer = jobExplorer;
    }

    /**
     * Lista as execuções mais recentes.
     *
     * @param limite quantidade máxima, limitada entre 1 e 100
     * @return resumos ordenados do mais recente para o mais antigo
     */
    public List<ExecucaoResumo> listarExecucoes(int limite) {
        int limiteSeguro = Math.max(1, Math.min(limite, 100));

        // O RowMapper explícito monta o DTO sem depender de mapeamento automático.
        return jdbcTemplate.query(SQL_EXECUCOES, (resultado, numeroLinha) -> new ExecucaoResumo(
                resultado.getLong("job_execution_id"),
                resultado.getString("job_name"),
                resultado.getLong("job_instance_id"),
                resultado.getString("status"),
                resultado.getString("exit_code"),
                resultado.getObject("start_time", java.time.LocalDateTime.class),
                resultado.getObject("end_time", java.time.LocalDateTime.class),
                resultado.getLong("lidos"),
                resultado.getLong("gravados"),
                resultado.getLong("pulados"),
                resultado.getString("parametros")), limiteSeguro);
    }

    /**
     * Detalha uma execução pelo id.
     *
     * @param id id da execução
     * @return detalhe com os steps
     */
    public ExecucaoDetalhe buscarExecucao(long id) {
        JobExecution execucao = jobExplorer.getJobExecution(id);
        if (execucao == null) {
            throw new ResponseStatusException(NOT_FOUND, "Execução não encontrada: " + id);
        }

        // Monta a lista de steps com laço explícito.
        List<StepResumo> steps = new ArrayList<>();
        Collection<StepExecution> stepExecutions = execucao.getStepExecutions();
        for (StepExecution step : stepExecutions) {
            long pulados = step.getReadSkipCount() + step.getProcessSkipCount() + step.getWriteSkipCount();
            steps.add(new StepResumo(
                    step.getId(),
                    step.getStepName(),
                    step.getStatus().name(),
                    step.getReadCount() + step.getReadSkipCount(),
                    step.getWriteCount(),
                    pulados,
                    step.getStartTime(),
                    step.getEndTime()));
        }

        return new ExecucaoDetalhe(
                execucao.getId(),
                execucao.getJobInstance().getJobName(),
                execucao.getJobInstance().getInstanceId(),
                execucao.getStatus().name(),
                execucao.getExitStatus().getExitCode(),
                execucao.getExitStatus().getExitDescription(),
                execucao.getCreateTime(),
                execucao.getStartTime(),
                execucao.getEndTime(),
                formatarParametros(execucao.getJobParameters().getParameters()),
                steps);
    }

    /**
     * Lista os relatórios de conciliação mais recentes.
     *
     * @param limite quantidade máxima, limitada entre 1 e 100
     * @return relatórios ordenados do mais recente para o mais antigo
     */
    public List<RelatorioResumo> listarRelatorios(int limite) {
        int limiteSeguro = Math.max(1, Math.min(limite, 100));
        return jdbcTemplate.query(SQL_RELATORIOS, (resultado, numeroLinha) -> new RelatorioResumo(
                resultado.getLong("id"),
                resultado.getLong("job_instance_id"),
                resultado.getLong("job_execution_id"),
                resultado.getString("arquivo"),
                resultado.getLong("total_lido"),
                resultado.getLong("total_gravado"),
                resultado.getLong("total_rejeitado"),
                resultado.getLong("total_duplicado"),
                resultado.getTimestamp("criado_em").toLocalDateTime()), limiteSeguro);
    }

    private String formatarParametros(Map<String, JobParameter<?>> parametros) {
        // Itera explicitamente para manter a ordem de retorno previsível e evitar streams.
        StringBuilder texto = new StringBuilder();
        for (Map.Entry<String, JobParameter<?>> entrada : parametros.entrySet()) {
            if (!texto.isEmpty()) {
                texto.append(", ");
            }
            texto.append(entrada.getKey()).append('=').append(entrada.getValue().getValue());
        }
        return texto.toString();
    }
}
