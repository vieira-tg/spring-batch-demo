package com.exemplo.importacaofinanceira.batch.processor;

import com.exemplo.importacaofinanceira.dominio.Categoria;
import com.exemplo.importacaofinanceira.dominio.FalhaSimuladaException;
import com.exemplo.importacaofinanceira.dominio.Transacao;
import com.exemplo.importacaofinanceira.dominio.TransacaoCsv;
import com.exemplo.importacaofinanceira.dominio.ValidacaoException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransacaoItemProcessorTest {

    private final TransacaoItemProcessor processor = new TransacaoItemProcessor(0L);

    @Test
    void deveValidarENormalizarUmaLinhaValida() throws Exception {
        TransacaoCsv entrada = linha(
                "  TX-0001  ",
                " ACC-0001 ",
                " 2025-03-15 ",
                " 10.5 ",
                " alimentacao ",
                "  Mercado ficticio  ",
                2L);

        Transacao transacao = processor.process(entrada);

        assertThat(transacao.idExterno()).isEqualTo("TX-0001");
        assertThat(transacao.conta()).isEqualTo("ACC-0001");
        assertThat(transacao.data()).isEqualTo(LocalDate.of(2025, 3, 15));
        assertThat(transacao.valor()).isEqualByComparingTo(new BigDecimal("10.50"));
        assertThat(transacao.categoria()).isEqualTo(Categoria.ALIMENTACAO);
        assertThat(transacao.descricao()).isEqualTo("Mercado ficticio");
        assertThat(transacao.numeroLinha()).isEqualTo(2L);
    }

    @Test
    void deveRejeitarCampoObrigatorioVazio() {
        TransacaoCsv entrada = linha("TX-0001", "", "2025-03-15", "10.00", "OUTROS", "x", 2L);

        assertThatThrownBy(() -> processor.process(entrada))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("Campo obrigatório vazio: conta");
    }

    @Test
    void deveRejeitarValorNaoNumerico() {
        TransacaoCsv entrada = linha("TX-0001", "ACC-1", "2025-03-15", "ABC", "OUTROS", "x", 2L);

        assertThatThrownBy(() -> processor.process(entrada))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("Valor inválido: ABC");
    }

    @Test
    void deveRejeitarDataInvalida() {
        TransacaoCsv entrada = linha("TX-0001", "ACC-1", "2025-02-30", "10.00", "OUTROS", "x", 2L);

        assertThatThrownBy(() -> processor.process(entrada))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("Data inválida: 2025-02-30");
    }

    @Test
    void deveRejeitarCategoriaDesconhecida() {
        TransacaoCsv entrada = linha("TX-0001", "ACC-1", "2025-03-15", "10.00", "INEXISTENTE", "x", 2L);

        assertThatThrownBy(() -> processor.process(entrada))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("Categoria desconhecida: INEXISTENTE");
    }

    @Test
    void deveRejeitarIdExternoInvalido() {
        TransacaoCsv entrada = linha("TX 1", "ACC-1", "2025-03-15", "10.00", "OUTROS", "x", 2L);

        assertThatThrownBy(() -> processor.process(entrada))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("id_externo inválido: TX 1");
    }

    @Test
    void deveRejeitarDescricaoMaiorQueOLimite() {
        String descricao = "x".repeat(256);
        TransacaoCsv entrada = linha("TX-0001", "ACC-1", "2025-03-15", "10.00", "OUTROS", descricao, 2L);

        assertThatThrownBy(() -> processor.process(entrada))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("descricao muito longa: 256 caracteres");
    }

    @Test
    void deveSimularFalhaNaLinhaConfigurada() {
        TransacaoItemProcessor processorComFalha = new TransacaoItemProcessor(22L);
        TransacaoCsv entrada = linha("TX-0001", "ACC-1", "2025-03-15", "10.00", "OUTROS", "x", 22L);

        assertThatThrownBy(() -> processorComFalha.process(entrada))
                .isInstanceOf(FalhaSimuladaException.class)
                .hasMessageContaining("linha 22");
    }

    @Test
    void naoDeveSimularFalhaEmOutraLinha() throws Exception {
        TransacaoItemProcessor processorComFalha = new TransacaoItemProcessor(22L);
        TransacaoCsv entrada = linha("TX-0001", "ACC-1", "2025-03-15", "10.00", "OUTROS", "x", 21L);

        assertThat(processorComFalha.process(entrada)).isNotNull();
    }

    private TransacaoCsv linha(String id, String conta, String data, String valor,
                               String categoria, String descricao, long numeroLinha) {
        return new TransacaoCsv(id, conta, data, valor, categoria, descricao,
                numeroLinha, "conteudo-" + numeroLinha);
    }
}
