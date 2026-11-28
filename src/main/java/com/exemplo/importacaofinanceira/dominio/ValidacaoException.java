package com.exemplo.importacaofinanceira.dominio;

/**
 * Falha de validação de uma linha. É tratada pela política de skip do job.
 */
public class ValidacaoException extends RuntimeException {

    public ValidacaoException(String motivo) {
        super(motivo);
    }
}
