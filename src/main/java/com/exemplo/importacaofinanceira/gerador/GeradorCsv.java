package com.exemplo.importacaofinanceira.gerador;

import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Gera um CSV fictício de transações, com casos inválidos e duplicados determinísticos.
 *
 * <p>A mesma seed sempre produz o mesmo arquivo, o que torna os testes e os benchmarks
 * reproduzíveis. Nenhum dado real é utilizado.</p>
 */
public class GeradorCsv {

    private static final String CABECALHO = "id_externo,conta,data,valor,categoria,descricao";
    private static final String[] CATEGORIAS = {
            "ALIMENTACAO", "TRANSPORTE", "MORADIA", "LAZER", "SAUDE", "EDUCACAO", "OUTROS"
    };

    /**
     * Gera o arquivo e devolve as estatísticas do que foi criado.
     *
     * @param destino caminho do CSV
     * @param linhas quantidade de linhas de dados (sem o cabeçalho)
     * @param seed semente reservada para evolução do gerador
     * @return estatísticas da geração
     * @throws IOException se não for possível escrever o arquivo
     */
    public ResultadoGeracao gerar(Path destino, long linhas, long seed) throws IOException {
        // Cria o diretório pai, quando necessário.
        Path pai = destino.toAbsolutePath().normalize().getParent();
        if (pai != null) {
            Files.createDirectories(pai);
        }

        // Contadores usados apenas para o resumo do gerador.
        long invalidas = 0;
        long duplicadas = 0;

        try (BufferedWriter escritor = Files.newBufferedWriter(destino, StandardCharsets.UTF_8)) {
            // Escreve o cabeçalho obrigatório.
            escritor.write(CABECALHO);
            escritor.newLine();

            // Gera cada linha de dados com um laço explícito.
            long deslocamento = Math.floorMod(seed, 97L);
            for (long i = 1; i <= linhas; i++) {
                // A seed desloca os valores, mantendo a mesma sequência para a mesma seed.
                long referencia = i + deslocamento;

                // Calcula a data fictícia dentro de um ano.
                LocalDate data = LocalDate.of(2025, 1, 1).plusDays(referencia % 365);

                // Calcula um valor fictício com duas casas decimais.
                BigDecimal valor = BigDecimal.valueOf((referencia * 37) % 100000, 2);

                // Calcula uma categoria válida de forma cíclica.
                String categoria = CATEGORIAS[(int) (referencia % CATEGORIAS.length)];

                // Define o identificador externo com o tamanho do arquivo como prefixo,
                // para que CSVs de 100 mil e 1 milhão de linhas não colidam entre si.
                String prefixo = "TX" + linhas + "-";
                String idExterno = prefixo + String.format(Locale.ROOT, "%012d", i);
                if (i % 20000 == 8) {
                    // Reutiliza um id de uma linha válida anterior do mesmo bloco.
                    idExterno = prefixo + String.format(Locale.ROOT, "%012d", i - 4);
                    duplicadas++;
                }

                // Define a conta fictícia; a cada bloco de 20 mil linhas uma fica vazia.
                String conta = "ACC-" + String.format(Locale.ROOT, "%06d", i % 5000);
                if (i % 20000 == 7) {
                    conta = "";
                    invalidas++;
                }

                // Monta o texto da data; a cada bloco de 20 mil linhas uma é inválida.
                String textoData = data.toString();
                if (i % 20000 == 6) {
                    textoData = "2025-02-30";
                    invalidas++;
                }

                // Monta o texto do valor; a cada bloco de 20 mil linhas um não é numérico.
                String textoValor = valor.toPlainString();
                if (i % 20000 == 5) {
                    textoValor = "ABC";
                    invalidas++;
                }

                // Monta a descrição sem vírgulas para preservar o formato CSV.
                String descricao = "Compra ficticia " + (i % 1000);

                // Escreve a linha no formato oficial.
                escritor.write(idExterno);
                escritor.write(',');
                escritor.write(conta);
                escritor.write(',');
                escritor.write(textoData);
                escritor.write(',');
                escritor.write(textoValor);
                escritor.write(',');
                escritor.write(categoria);
                escritor.write(',');
                escritor.write(descricao);
                escritor.newLine();
            }
        }

        // Retorna o resumo para o log do comando.
        return new ResultadoGeracao(destino.toAbsolutePath().normalize(), linhas, invalidas, duplicadas, seed);
    }

    /**
     * Resumo da geração.
     *
     * @param arquivo caminho absoluto do arquivo
     * @param linhas linhas de dados geradas
     * @param linhasInvalidas linhas com valor, data ou campo obrigatório inválido
     * @param linhasDuplicadas linhas com id_externo repetido
     * @param seed semente utilizada
     */
    public record ResultadoGeracao(
            Path arquivo,
            long linhas,
            long linhasInvalidas,
            long linhasDuplicadas,
            long seed) {
    }
}
