package com.exemplo.importacaofinanceira.batch.processor;

import com.exemplo.importacaofinanceira.dominio.Categoria;
import com.exemplo.importacaofinanceira.dominio.FalhaSimuladaException;
import com.exemplo.importacaofinanceira.dominio.Transacao;
import com.exemplo.importacaofinanceira.dominio.TransacaoCsv;
import com.exemplo.importacaofinanceira.dominio.ValidacaoException;
import org.springframework.batch.item.ItemProcessor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Valida e normaliza uma linha crua do CSV.
 * Toda decisão de negócio fica concentrada aqui, fora de listeners.
 */
public class TransacaoItemProcessor implements ItemProcessor<TransacaoCsv, Transacao> {

    private static final int TAMANHO_MAXIMO_DESCRICAO = 255;
    private static final int TAMANHO_MAXIMO_ID_EXTERNO = 64;
    private static final Pattern PADRAO_ID_EXTERNO = Pattern.compile("^[A-Za-z0-9_-]{3,64}$");

    private final long falharNaLinha;

    public TransacaoItemProcessor(long falharNaLinha) {
        this.falharNaLinha = falharNaLinha;
    }

    @Override
    public Transacao process(TransacaoCsv item) {
        // 1. Valida os campos obrigatórios percorrendo a lista explícita de colunas.
        String[] valores = {
                item.idExterno(), item.conta(), item.data(), item.valor(), item.categoria()
        };
        String[] nomes = {"id_externo", "conta", "data", "valor", "categoria"};
        for (int i = 0; i < valores.length; i++) {
            // Campo nulo ou composto apenas por espaços é rejeitado.
            if (valores[i] == null || valores[i].trim().isEmpty()) {
                throw new ValidacaoException("Campo obrigatório vazio: " + nomes[i]);
            }
        }

        // 2. Normaliza e valida o identificador externo.
        String idExterno = item.idExterno().trim();
        if (idExterno.length() > TAMANHO_MAXIMO_ID_EXTERNO) {
            throw new ValidacaoException("id_externo muito longo: " + idExterno.length() + " caracteres");
        }
        if (!PADRAO_ID_EXTERNO.matcher(idExterno).matches()) {
            throw new ValidacaoException("id_externo inválido: " + idExterno);
        }

        // 3. Normaliza e converte a data no formato ISO.
        String textoData = item.data().trim();
        LocalDate data;
        try {
            data = LocalDate.parse(textoData, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException excecao) {
            throw new ValidacaoException("Data inválida: " + textoData);
        }

        // 4. Normaliza e converte o valor monetário.
        String textoValor = item.valor().trim();
        BigDecimal valor;
        try {
            valor = new BigDecimal(textoValor).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException excecao) {
            throw new ValidacaoException("Valor inválido: " + textoValor);
        }

        // 5. Normaliza a categoria e procura na lista de categorias conhecidas.
        String textoCategoria = item.categoria().trim().toUpperCase(Locale.ROOT);
        Categoria categoria = Categoria.buscar(textoCategoria);
        if (categoria == null) {
            throw new ValidacaoException("Categoria desconhecida: " + textoCategoria);
        }

        // 6. Normaliza a conta e a descrição opcional.
        String conta = item.conta().trim();
        if (conta.length() > 32) {
            throw new ValidacaoException("conta muito longa: " + conta.length() + " caracteres");
        }
        String descricao = item.descricao() == null ? "" : item.descricao().trim();
        if (descricao.length() > TAMANHO_MAXIMO_DESCRICAO) {
            throw new ValidacaoException("descricao muito longa: " + descricao.length() + " caracteres");
        }

        // 7. Simula uma falha não pulável na linha física configurada.
        if (falharNaLinha > 0 && item.numeroLinha() == falharNaLinha) {
            throw new FalhaSimuladaException(
                    "Falha simulada na linha " + falharNaLinha + " para demonstrar restart");
        }

        // 8. Monta a transação validada e normalizada para o writer.
        return new Transacao(idExterno, conta, data, valor, categoria, descricao, item.numeroLinha());
    }
}
