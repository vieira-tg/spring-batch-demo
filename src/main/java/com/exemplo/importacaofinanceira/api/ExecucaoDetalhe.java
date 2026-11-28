package com.exemplo.importacaofinanceira.api;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Detalhe de uma execução, incluindo os steps.
 */
public record ExecucaoDetalhe(
        Long id,
        String job,
        Long instanciaId,
        String status,
        String exitCode,
        String exitMessage,
        LocalDateTime criadaEm,
        LocalDateTime iniciadaEm,
        LocalDateTime finalizadaEm,
        String parametros,
        List<StepResumo> steps) {
}
