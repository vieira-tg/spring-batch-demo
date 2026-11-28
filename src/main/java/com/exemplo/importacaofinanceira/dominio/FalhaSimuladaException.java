package com.exemplo.importacaofinanceira.dominio;

/**
 * Falha proposital usada no modo de demonstração de restart.
 * Não é pulável: o job precisa falhar para que o restart seja exercitado.
 */
public class FalhaSimuladaException extends RuntimeException {

    public FalhaSimuladaException(String message) {
        super(message);
    }
}
