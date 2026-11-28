package com.exemplo.importacaofinanceira.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Transação validada e normalizada, pronta para gravação.
 *
 * @param idExterno identificador único da transação na origem
 * @param conta identificador fictício da conta
 * @param data data da transação
 * @param valor valor da transação
 * @param categoria categoria normalizada
 * @param descricao descrição normalizada
 * @param numeroLinha linha física do CSV (o cabeçalho é a linha 1)
 */
public record Transacao(
        String idExterno,
        String conta,
        LocalDate data,
        BigDecimal valor,
        Categoria categoria,
        String descricao,
        long numeroLinha) {
}
