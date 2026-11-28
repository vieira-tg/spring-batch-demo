package com.exemplo.importacaofinanceira.dominio;

/**
 * Categorias fictícias aceitas na importação.
 */
public enum Categoria {

    ALIMENTACAO,
    TRANSPORTE,
    MORADIA,
    LAZER,
    SAUDE,
    EDUCACAO,
    OUTROS;

    /**
     * Busca a categoria pelo nome normalizado, sem lançar exceção.
     *
     * @param valor nome recebido no CSV
     * @return categoria encontrada ou {@code null}
     */
    public static Categoria buscar(String valor) {
        // Percorre todas as categorias conhecidas para comparar de forma explícita.
        Categoria[] categorias = values();
        for (int i = 0; i < categorias.length; i++) {
            // Compara o nome já normalizado em maiúsculas.
            if (categorias[i].name().equals(valor)) {
                return categorias[i];
            }
        }
        // Nenhuma categoria corresponde ao valor recebido.
        return null;
    }
}
