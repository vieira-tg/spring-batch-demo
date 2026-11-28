package com.exemplo.importacaofinanceira.batch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.repository.JobRestartException;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Dispara o job pela linha de comando.
 *
 * <p>Exemplos:</p>
 * <pre>
 * --arquivo=dados/transacoes-100k.csv
 * --arquivo=dados/transacoes-100k.csv --falharNaLinha=50001
 * --arquivo=dados/transacoes-100k.csv --execucao=2
 * </pre>
 *
 * <p>O caminho do arquivo e o valor de {@code execucao} identificam o {@code JobInstance}.
 * {@code falharNaLinha} é deliberadamente não identificador, para que o restart com os mesmos
 * parâmetros de arquivo retome a execução sem criar uma nova instância.</p>
 */
@Component
@Profile("!gerador")
public class ImportacaoJobRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(ImportacaoJobRunner.class);

    private final JobLauncher jobLauncher;
    private final Job job;

    public ImportacaoJobRunner(JobLauncher jobLauncher, Job job) {
        this.jobLauncher = jobLauncher;
        this.job = job;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Sem --arquivo, a aplicação sobe apenas para expor a API e as métricas.
        List<String> valoresArquivo = args.getOptionValues("arquivo");
        if (valoresArquivo == null || valoresArquivo.isEmpty()) {
            LOG.info("Nenhum --arquivo informado; o job não será disparado nesta inicialização.");
            return;
        }

        // Normaliza o caminho para que restarts apontem exatamente para o mesmo recurso.
        Path arquivo = Path.of(valoresArquivo.get(0)).toAbsolutePath().normalize();
        if (!Files.isRegularFile(arquivo) || !Files.isReadable(arquivo)) {
            throw new IllegalArgumentException("Arquivo inexistente ou sem permissão de leitura: " + arquivo);
        }

        // Monta os parâmetros identificadores do JobInstance.
        JobParametersBuilder parametros = new JobParametersBuilder();
        parametros.addString("arquivo", arquivo.toString(), true);

        // Uma execução explícita permite reimportar o mesmo arquivo em uma nova instância.
        List<String> valoresExecucao = args.getOptionValues("execucao");
        if (valoresExecucao != null && !valoresExecucao.isEmpty()) {
            parametros.addString("execucao", valoresExecucao.get(0), true);
        }

        // A falha simulada é um parâmetro de demonstração e não pode mudar a identidade do job.
        List<String> valoresFalha = args.getOptionValues("falharNaLinha");
        if (valoresFalha != null && !valoresFalha.isEmpty()) {
            long falharNaLinha = lerLong("falharNaLinha", valoresFalha.get(0));
            if (falharNaLinha > 0) {
                parametros.addLong("falharNaLinha", falharNaLinha, false);
            }
        }

        JobParameters jobParameters = parametros.toJobParameters();
        LOG.info("Disparando job={} com parâmetros={}", ImportacaoJobConfig.JOB_NAME, jobParameters);

        // O JobLauncher é síncrono; ao retornar, o step 1 e o relatório já terminaram.
        JobExecution execucao;
        try {
            execucao = jobLauncher.run(job, jobParameters);
        } catch (JobInstanceAlreadyCompleteException excecao) {
            LOG.warn("A importação deste arquivo já foi concluída. "
                    + "Informe --execucao=<novo-valor> para reimportar em uma nova instância.");
            return;
        } catch (JobExecutionAlreadyRunningException excecao) {
            LOG.warn("Já existe uma execução em andamento para esta importação.");
            return;
        } catch (JobRestartException excecao) {
            LOG.warn("Não foi possível reiniciar a importação: {}", excecao.getMessage());
            return;
        }

        LOG.info("Execução concluída: id={}, status={}, exitStatus={}",
                execucao.getId(), execucao.getStatus(), execucao.getExitStatus());

        if (!execucao.getStatus().isRunning() && execucao.getStatus().isUnsuccessful()) {
            LOG.warn("O job terminou com falha. Reexecute com o mesmo --arquivo para fazer restart.");
        }
    }

    private long lerLong(String nome, String valor) {
        try {
            // Converte o argumento textual em long, com mensagem clara em caso de erro.
            return Long.parseLong(valor.trim());
        } catch (NumberFormatException excecao) {
            throw new IllegalArgumentException("Valor inválido para --" + nome + ": " + valor, excecao);
        }
    }
}
