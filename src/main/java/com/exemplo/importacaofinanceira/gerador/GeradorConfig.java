package com.exemplo.importacaofinanceira.gerador;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Disponibiliza o gerador como bean para o comando de perfil {@code gerador}.
 */
@Configuration
public class GeradorConfig {

    @Bean
    public GeradorCsv geradorCsv() {
        return new GeradorCsv();
    }
}
