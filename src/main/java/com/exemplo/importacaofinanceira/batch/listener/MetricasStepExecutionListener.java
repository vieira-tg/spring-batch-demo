package com.exemplo.importacaofinanceira.batch.listener;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.StepExecutionListener;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Publica contadores de itens lidos, gravados e pulados ao final de cada step.
 *
 * <p>É observabilidade pura: não altera o fluxo, não decide nada e não toca no domínio.
 * A quantidade gravada é consultada no banco para refletir inserts efetivos, e não
 * tentativas que conflitaram com um {@code id_externo} existente.</p>
 */
public class MetricasStepExecutionListener implements StepExecutionListener {

    private static final String SQL_GRAVADOS =
            "SELECT count(*) FROM transacao WHERE job_execution_id = ?";

    private final MeterRegistry meterRegistry;
    private final JdbcTemplate jdbcTemplate;

    public MetricasStepExecutionListener(MeterRegistry meterRegistry, JdbcTemplate jdbcTemplate) {
        this.meterRegistry = meterRegistry;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void beforeStep(StepExecution stepExecution) {
        // Nenhuma ação necessária antes da execução.
    }

    @Override
    public ExitStatus afterStep(StepExecution stepExecution) {
        // Identifica job e step para separar as séries no Prometheus.
        String job = stepExecution.getJobExecution().getJobInstance().getJobName();
        String step = stepExecution.getStepName();

        // Soma os três tipos de skip contabilizados pelo Spring Batch.
        long pulados = stepExecution.getReadSkipCount()
                + stepExecution.getProcessSkipCount()
                + stepExecution.getWriteSkipCount();

        // Lidos inclui as linhas consumidas que falharam no parse e foram puladas.
        long lidos = stepExecution.getReadCount() + stepExecution.getReadSkipCount();

        // Gravados é consultado no banco para excluir conflitos de idempotência.
        Long gravados = jdbcTemplate.queryForObject(
                SQL_GRAVADOS, Long.class, stepExecution.getJobExecutionId());
        long totalGravado = gravados == null ? 0L : gravados;

        // Registra os contadores de aplicação, além das métricas nativas spring.batch.*.
        incrementar("batch.itens.lidos", job, step, lidos);
        incrementar("batch.itens.gravados", job, step, totalGravado);
        incrementar("batch.itens.pulados", job, step, pulados);

        // Não interfere no exit status definido pelo step.
        return stepExecution.getExitStatus();
    }

    private void incrementar(String nome, String job, String step, long quantidade) {
        // Evita criar séries com incremento zero em steps sem leitura/escrita.
        if (quantidade <= 0) {
            return;
        }
        Counter contador = Counter.builder(nome)
                .description("Contador de itens da importacao")
                .tag("job", job)
                .tag("step", step)
                .register(meterRegistry);
        contador.increment(quantidade);
    }
}
