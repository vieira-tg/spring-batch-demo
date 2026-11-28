package com.exemplo.importacaofinanceira.gerador;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GeradorCsvTest {

    @TempDir
    Path tempDir;

    @Test
    void deveGerarCabecalhoLinhasInvalidasEDuplicadas() throws Exception {
        Path arquivo = tempDir.resolve("transacoes.csv");
        GeradorCsv gerador = new GeradorCsv();

        GeradorCsv.ResultadoGeracao resultado = gerador.gerar(arquivo, 25, 20261128);

        List<String> linhas = Files.readAllLines(arquivo, StandardCharsets.UTF_8);
        assertThat(linhas).hasSize(26);
        assertThat(linhas.getFirst()).isEqualTo("id_externo,conta,data,valor,categoria,descricao");

        // Linhas de dados: 1..25; os casos inválidos ficam nas linhas 5, 6 e 7.
        assertThat(linhas.get(5)).contains(",ABC,");
        assertThat(linhas.get(6)).contains(",2025-02-30,");
        assertThat(linhas.get(7)).contains(",,");

        // A linha 8 reutiliza o id_externo da linha 4.
        assertThat(linhas.get(8).split(",")[0]).isEqualTo(linhas.get(4).split(",")[0]);

        assertThat(resultado.linhas()).isEqualTo(25);
        assertThat(resultado.linhasInvalidas()).isEqualTo(3);
        assertThat(resultado.linhasDuplicadas()).isEqualTo(1);
        assertThat(resultado.arquivo()).isEqualTo(arquivo.toAbsolutePath().normalize());
    }

    @Test
    void deveSerDeterministicoParaAMesmaSeed() throws Exception {
        Path primeiro = tempDir.resolve("primeiro.csv");
        Path segundo = tempDir.resolve("segundo.csv");
        GeradorCsv gerador = new GeradorCsv();

        gerador.gerar(primeiro, 100, 7);
        gerador.gerar(segundo, 100, 7);

        assertThat(Files.readString(primeiro)).isEqualTo(Files.readString(segundo));
    }
}
