package com.exemplo.importacaofinanceira.batch.listener;

import com.exemplo.importacaofinanceira.dominio.ValidacaoException;
import org.springframework.batch.item.file.FlatFileParseException;

/**
 * Traduz exceções de parse e validação em um motivo curto para a tabela de rejeições.
 */
public final class MotivoRejeicao {

    private static final int TAMANHO_MAXIMO_MOTIVO = 500;

    private MotivoRejeicao() {
    }

    /**
     * Descreve a causa de uma rejeição sem expor stack trace ou dados sensíveis.
     *
     * @param erro exceção capturada pelo skip
     * @return motivo legível e limitado ao tamanho da coluna
     */
    public static String descrever(Throwable erro) {
        String motivo;

        // Erros de validação já carregam a mensagem de negócio pronta.
        if (erro instanceof ValidacaoException validacao) {
            motivo = validacao.getMessage();
        }
        // Erros de parse são enriquecidos com a causa imediata, quando existir.
        else if (erro instanceof FlatFileParseException parse) {
            Throwable causa = parse.getCause();
            if (causa != null && causa.getMessage() != null && !causa.getMessage().isBlank()) {
                motivo = "Erro de parse: " + causa.getMessage();
            } else {
                motivo = "Erro de parse: estrutura inválida";
            }
        }
        // Qualquer outra falha é registrada de forma genérica para não perder a linha.
        else {
            String mensagem = erro.getMessage();
            motivo = "Erro inesperado: " + erro.getClass().getSimpleName()
                    + (mensagem == null || mensagem.isBlank() ? "" : ": " + mensagem);
        }

        // Garante que o motivo caiba na coluna varchar(500).
        if (motivo.length() > TAMANHO_MAXIMO_MOTIVO) {
            return motivo.substring(0, TAMANHO_MAXIMO_MOTIVO);
        }
        return motivo;
    }
}
