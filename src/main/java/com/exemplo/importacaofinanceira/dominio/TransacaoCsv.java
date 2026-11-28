package com.exemplo.importacaofinanceira.dominio;

/**
 * Linha crua do CSV, ainda sem validação de negócio.
 *
 * @param idExterno valor bruto do identificador externo
 * @param conta valor bruto da conta
 * @param data valor bruto da data
 * @param valor valor bruto do valor
 * @param categoria valor bruto da categoria
 * @param descricao valor bruto da descrição
 * @param numeroLinha linha física do CSV (o cabeçalho é a linha 1)
 * @param conteudoBruto conteúdo original da linha, usado em rejeições
 */
public record TransacaoCsv(
        String idExterno,
        String conta,
        String data,
        String valor,
        String categoria,
        String descricao,
        long numeroLinha,
        String conteudoBruto) {
}
