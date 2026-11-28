package com.exemplo.importacaofinanceira.integracao;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ImportacaoJobIntegrationTest extends IntegracaoBase {

    @Autowired
    private JobExplorer jobExplorer;

    @Autowired
    private MockMvc mockMvc;

    @TempDir
    Path tempDir;

    @Test
    void deveImportarLinhasValidasRegistrarRejeicoesEGerarRelatorio() throws Exception {
        Path arquivo = criarCsv(tempDir, "completo.csv",
                "TX-0001,ACC-1,2025-01-01,10.00,ALIMENTACAO,ok",
                "TX-0002,ACC-2,2025-01-02,20.50,TRANSPORTE,ok",
                "TX-0003,ACC-3,2025-02-30,30.00,LAZER,data invalida",
                "TX-0004,,2025-01-04,40.00,SAUDE,conta vazia",
                "TX-0005,ACC-5,2025-01-05,ABC,MORADIA,valor invalido",
                "TX-0006,ACC-6,2025-01-06,60.00,CATEGORIA_INVALIDA,categoria invalida",
                "TX-0001,ACC-7,2025-01-07,70.00,OUTROS,duplicado",
                "TX-0008,ACC-8,2025-01-08,80.00,OUTROS");

        JobExecution execucao = executar(arquivo, null, "completo");

        assertThat(execucao.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(execucao.getExitStatus().getExitCode()).isEqualTo("CONCLUIDO");

        Integer transacoes = jdbcTemplate.queryForObject("SELECT count(*) FROM transacao", Integer.class);
        assertThat(transacoes).isEqualTo(2);

        List<Map<String, Object>> rejeicoes = jdbcTemplate.queryForList(
                "SELECT numero_linha, motivo FROM linha_rejeitada ORDER BY numero_linha");
        assertThat(rejeicoes).hasSize(5);
        assertThat(rejeicoes.get(0).get("numero_linha")).isEqualTo(4L);
        assertThat(rejeicoes.get(0).get("motivo")).isEqualTo("Data inválida: 2025-02-30");
        assertThat(rejeicoes.get(1).get("numero_linha")).isEqualTo(5L);
        assertThat(rejeicoes.get(1).get("motivo")).isEqualTo("Campo obrigatório vazio: conta");
        assertThat(rejeicoes.get(2).get("numero_linha")).isEqualTo(6L);
        assertThat(rejeicoes.get(2).get("motivo")).isEqualTo("Valor inválido: ABC");
        assertThat(rejeicoes.get(3).get("numero_linha")).isEqualTo(7L);
        assertThat(rejeicoes.get(3).get("motivo")).isEqualTo("Categoria desconhecida: CATEGORIA_INVALIDA");
        assertThat((String) rejeicoes.get(4).get("motivo")).startsWith("Erro de parse");

        Map<String, Object> relatorio = jdbcTemplate.queryForMap(
                "SELECT total_lido, total_gravado, total_rejeitado, total_duplicado " +
                        "FROM relatorio_conciliacao WHERE job_instance_id = ?",
                execucao.getJobInstance().getInstanceId());
        assertThat(relatorio.get("total_lido")).isEqualTo(8L);
        assertThat(relatorio.get("total_gravado")).isEqualTo(2L);
        assertThat(relatorio.get("total_rejeitado")).isEqualTo(5L);
        assertThat(relatorio.get("total_duplicado")).isEqualTo(1L);

        // A API de status consulta os dados persistidos sem disparar novo job.
        mockMvc.perform(get("/api/execucoes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[0].lidos").value(8))
                .andExpect(jsonPath("$[0].gravados").value(2))
                .andExpect(jsonPath("$[0].pulados").value(5));

        mockMvc.perform(get("/api/execucoes/{id}", execucao.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps.length()").value(2));

        mockMvc.perform(get("/api/relatorios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalGravado").value(2))
                .andExpect(jsonPath("$[0].totalRejeitado").value(5))
                .andExpect(jsonPath("$[0].totalDuplicado").value(1));
    }

    @Test
    void deveRetomarDoUltimoChunkConfirmadoSemReprocessarNemDuplicar() throws Exception {
        String[] linhas = new String[30];
        for (int i = 1; i <= 30; i++) {
            linhas[i - 1] = String.format("TX-R-%04d,ACC-%04d,2025-01-01,10.00,OUTROS,linha %d", i, i, i);
        }
        Path arquivo = criarCsv(tempDir, "restart.csv", linhas);

        // A linha física 22 corresponde à 21ª linha de dados; o terceiro chunk falha.
        JobExecution primeira = executar(arquivo, 22L, "restart");
        assertThat(primeira.getStatus()).isEqualTo(BatchStatus.FAILED);

        Integer gravadasAntes = jdbcTemplate.queryForObject("SELECT count(*) FROM transacao", Integer.class);
        assertThat(gravadasAntes).isEqualTo(20);
        Integer relatoriosAntes = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM relatorio_conciliacao", Integer.class);
        assertThat(relatoriosAntes).isZero();

        // Reexecuta com os mesmos parâmetros identificadores e sem a falha simulada.
        JobExecution segunda = executar(arquivo, null, "restart");
        assertThat(segunda.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(segunda.getJobInstance().getInstanceId())
                .isEqualTo(primeira.getJobInstance().getInstanceId());

        List<JobExecution> execucoes = new ArrayList<>(
                jobExplorer.getJobExecutions(primeira.getJobInstance()));
        execucoes.sort(Comparator.comparing(JobExecution::getId));
        assertThat(execucoes).hasSize(2);

        StepExecution stepImportacao = null;
        for (StepExecution step : segunda.getStepExecutions()) {
            if ("importarTransacoes".equals(step.getStepName())) {
                stepImportacao = step;
            }
        }
        assertThat(stepImportacao).isNotNull();
        // Restart lê apenas as 10 linhas que estavam no chunk que falhou.
        assertThat(stepImportacao.getReadCount()).isEqualTo(10);
        assertThat(stepImportacao.getWriteCount()).isEqualTo(10);

        Integer total = jdbcTemplate.queryForObject("SELECT count(*) FROM transacao", Integer.class);
        Integer distintos = jdbcTemplate.queryForObject(
                "SELECT count(DISTINCT id_externo) FROM transacao", Integer.class);
        assertThat(total).isEqualTo(30);
        assertThat(distintos).isEqualTo(30);

        Map<String, Object> relatorio = jdbcTemplate.queryForMap(
                "SELECT total_lido, total_gravado, total_rejeitado, total_duplicado " +
                        "FROM relatorio_conciliacao WHERE job_instance_id = ?",
                segunda.getJobInstance().getInstanceId());
        assertThat(relatorio.get("total_lido")).isEqualTo(30L);
        assertThat(relatorio.get("total_gravado")).isEqualTo(30L);
        assertThat(relatorio.get("total_rejeitado")).isEqualTo(0L);
        assertThat(relatorio.get("total_duplicado")).isEqualTo(0L);
    }

    @Test
    void deveSerIdempotenteAoReimportarOMesmoArquivo() throws Exception {
        Path arquivo = criarCsv(tempDir, "idempotente.csv",
                "TX-I-0001,ACC-1,2025-01-01,10.00,ALIMENTACAO,um",
                "TX-I-0002,ACC-2,2025-01-02,20.00,TRANSPORTE,dois",
                "TX-I-0003,ACC-3,2025-01-03,30.00,LAZER,tres");

        JobExecution primeira = executar(arquivo, null, "idem-1");
        assertThat(primeira.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        JobExecution segunda = executar(arquivo, null, "idem-2");
        assertThat(segunda.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(segunda.getJobInstance().getInstanceId())
                .isNotEqualTo(primeira.getJobInstance().getInstanceId());

        Integer total = jdbcTemplate.queryForObject("SELECT count(*) FROM transacao", Integer.class);
        assertThat(total).isEqualTo(3);

        Map<String, Object> relatorioSegunda = jdbcTemplate.queryForMap(
                "SELECT total_lido, total_gravado, total_rejeitado, total_duplicado " +
                        "FROM relatorio_conciliacao WHERE job_instance_id = ?",
                segunda.getJobInstance().getInstanceId());
        assertThat(relatorioSegunda.get("total_lido")).isEqualTo(3L);
        assertThat(relatorioSegunda.get("total_gravado")).isEqualTo(0L);
        assertThat(relatorioSegunda.get("total_rejeitado")).isEqualTo(0L);
        assertThat(relatorioSegunda.get("total_duplicado")).isEqualTo(3L);
    }
}
