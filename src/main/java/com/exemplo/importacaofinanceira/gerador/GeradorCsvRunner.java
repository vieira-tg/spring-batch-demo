package com.exemplo.importacaofinanceira.gerador;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * Comando de geração de CSV, ativado pelo perfil {@code gerador}.
 *
 * <pre>
 * java -jar app.jar --spring.profiles.active=gerador \
 *   --app.gerador.linhas=100000 --app.gerador.saida=dados/transacoes-100k.csv
 * </pre>
 */
@Component
@Profile("gerador")
public class GeradorCsvRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(GeradorCsvRunner.class);

    private final GeradorCsv geradorCsv;
    private final ApplicationContext applicationContext;
    private final long linhas;
    private final Path saida;
    private final long seed;

    public GeradorCsvRunner(
            GeradorCsv geradorCsv,
            ApplicationContext applicationContext,
            @Value("${app.gerador.linhas:100000}") long linhas,
            @Value("${app.gerador.saida:dados/transacoes-100k.csv}") String saida,
            @Value("${app.gerador.seed:20261128}") long seed) {
        this.geradorCsv = geradorCsv;
        this.applicationContext = applicationContext;
        this.linhas = linhas;
        this.saida = Path.of(saida).toAbsolutePath().normalize();
        this.seed = seed;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Gera o arquivo solicitado.
        GeradorCsv.ResultadoGeracao resultado = geradorCsv.gerar(saida, linhas, seed);

        // Loga o resumo com os casos inválidos e duplicados criados de propósito.
        LOG.info("CSV gerado: arquivo={}, linhas={}, invalidas={}, duplicadas={}, seed={}",
                resultado.arquivo(), resultado.linhas(), resultado.linhasInvalidas(),
                resultado.linhasDuplicadas(), resultado.seed());

        // Encerra o comando com código 0; o perfil gerador não sobe servidor web.
        System.exit(SpringApplication.exit(applicationContext, () -> 0));
    }
}
