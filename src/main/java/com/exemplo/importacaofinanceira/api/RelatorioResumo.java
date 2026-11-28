package com.exemplo.importacaofinanceira.api;

import java.time.LocalDateTime;

/**
 * Relatório de conciliação exposto pela API.
 */
public record RelatorioResumo(
        Long id,
        Long jobInstanceId,
        Long jobExecutionId,
        String arquivo,
        long totalLido,
        long totalGravado,
        long totalRejeitado,
        long totalDuplicado,
        LocalDateTime criadoEm) {
}
