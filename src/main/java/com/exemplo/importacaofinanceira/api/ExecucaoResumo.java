package com.exemplo.importacaofinanceira.api;

import java.time.LocalDateTime;

/**
 * Resumo de uma execução do job para o endpoint REST.
 */
public record ExecucaoResumo(
        Long id,
        String job,
        Long instanciaId,
        String status,
        String exitCode,
        LocalDateTime iniciadaEm,
        LocalDateTime finalizadaEm,
        long lidos,
        long gravados,
        long pulados,
        String parametros) {
}
