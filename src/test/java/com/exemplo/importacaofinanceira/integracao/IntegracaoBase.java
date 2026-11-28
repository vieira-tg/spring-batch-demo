package com.exemplo.importacaofinanceira.integracao;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Base dos testes de integração com PostgreSQL real.
 */
@SpringBootTest(properties = {
        "app.batch.chunk-size=10",
        "spring.batch.job.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
abstract class IntegracaoBase {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    protected JobLauncher jobLauncher;

    @Autowired
    protected Job job;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @BeforeEach
    void limparBanco() {
        // Remove dados de dominio e metadados de execucoes entre testes.
        jdbcTemplate.execute("""
                TRUNCATE TABLE
                    batch_step_execution_context,
                    batch_step_execution,
                    batch_job_execution_context,
                    batch_job_execution_params,
                    batch_job_execution,
                    batch_job_instance,
                    transacao,
                    linha_rejeitada,
                    importacao,
                    relatorio_conciliacao
                RESTART IDENTITY CASCADE
                """);
    }

    protected JobExecution executar(Path arquivo, Long falharNaLinha, String execucao) throws Exception {
        // Monta os mesmos parametros usados pelo runner de linha de comando.
        JobParametersBuilder builder = new JobParametersBuilder();
        builder.addString("arquivo", arquivo.toAbsolutePath().normalize().toString(), true);
        if (execucao != null) {
            builder.addString("execucao", execucao, true);
        }
        if (falharNaLinha != null && falharNaLinha > 0) {
            builder.addLong("falharNaLinha", falharNaLinha, false);
        }
        JobParameters parametros = builder.toJobParameters();
        return jobLauncher.run(job, parametros);
    }

    protected Path criarCsv(Path diretorio, String nome, String... linhas) throws Exception {
        StringBuilder conteudo = new StringBuilder("id_externo,conta,data,valor,categoria,descricao\n");
        for (int i = 0; i < linhas.length; i++) {
            conteudo.append(linhas[i]).append('\n');
        }
        Path arquivo = diretorio.resolve(nome);
        Files.writeString(arquivo, conteudo.toString(), StandardCharsets.UTF_8);
        return arquivo;
    }
}
