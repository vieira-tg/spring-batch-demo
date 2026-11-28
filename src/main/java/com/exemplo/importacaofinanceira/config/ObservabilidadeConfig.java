package com.exemplo.importacaofinanceira.config;

import io.micrometer.core.instrument.config.MeterFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Ajustes de observabilidade.
 */
@Configuration
public class ObservabilidadeConfig {

    /**
     * Evita a colisão de tags do medidor de job ativo no registry Prometheus.
     *
     * <p>O Spring Batch 5.2 registra o job ativo como long task timer e o Prometheus
     * normaliza o nome para {@code spring_batch_job_active_seconds}; a combinação com as
     * tags do timer de job gera conflito de cardinalidade. As métricas de duração do job
     * e do step continuam disponíveis.</p>
     *
     * @return filtro que remove apenas o medidor de job ativo
     */
    @Bean
    public MeterFilter filtroMetricaJobAtivo() {
        return MeterFilter.deny(id -> "spring.batch.job.active".equals(id.getName()));
    }
}
