package com.exemplo.importacaofinanceira.api;

import java.time.LocalDateTime;

/**
 * Estatísticas de um step dentro de uma execução.
 */
public record StepResumo(
        Long id,
        String nome,
        String status,
        long lidos,
        long gravados,
        long pulados,
        LocalDateTime iniciadoEm,
        LocalDateTime finalizadoEm) {
}
