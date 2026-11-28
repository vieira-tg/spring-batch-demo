package com.exemplo.importacaofinanceira.batch;

import com.exemplo.importacaofinanceira.batch.listener.ImportacaoJobExecutionListener;
import com.exemplo.importacaofinanceira.batch.listener.LinhaRejeitadaSkipListener;
import com.exemplo.importacaofinanceira.batch.listener.MetricasStepExecutionListener;
import com.exemplo.importacaofinanceira.batch.processor.TransacaoItemProcessor;
import com.exemplo.importacaofinanceira.batch.reader.TransacaoLineMapper;
import com.exemplo.importacaofinanceira.batch.tasklet.RelatorioConciliacaoTasklet;
import com.exemplo.importacaofinanceira.batch.writer.ContabilizandoJdbcBatchItemWriter;
import com.exemplo.importacaofinanceira.batch.writer.TransacaoSqlParameterSourceProvider;
import com.exemplo.importacaofinanceira.dominio.Transacao;
import com.exemplo.importacaofinanceira.dominio.TransacaoCsv;
import com.exemplo.importacaofinanceira.dominio.ValidacaoException;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.FaultTolerantStepBuilder;
import org.springframework.batch.core.step.builder.SimpleStepBuilder;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.skip.LimitCheckingItemSkipPolicy;
import org.springframework.batch.core.step.skip.SkipPolicy;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.support.SynchronizedItemStreamReader;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.PathResource;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

/**
 * Configuração do job de importação e do step de relatório.
 *
 * <p>O job é composto por dois steps sequenciais: importação em chunks e conciliação.
 * O processamento paralelo é opcional e controlado por propriedade.</p>
 */
@Configuration
@Profile("!gerador")
public class ImportacaoJobConfig {

    public static final String JOB_NAME = "importarTransacoes";
    public static final String STEP_IMPORTAR = "importarTransacoes";
    public static final String STEP_RELATORIO = "gerarRelatorioConciliacao";

    private static final String SQL_INSERT = """
            INSERT INTO transacao
                (id_externo, conta, data, valor, categoria, descricao,
                 numero_linha, job_instance_id, job_execution_id)
            VALUES
                (:idExterno, :conta, :data, :valor, :categoria, :descricao,
                 :numeroLinha, :jobInstanceId, :jobExecutionId)
            ON CONFLICT (id_externo) DO NOTHING
            """;

    @Bean
    public Job importarTransacoesJob(JobRepository jobRepository,
                                     @Qualifier("stepImportarTransacoes") Step stepImportacao,
                                     @Qualifier("stepGerarRelatorioConciliacao") Step stepRelatorio,
                                     ImportacaoJobExecutionListener importacaoListener) {
        // O listener cria a linha de controle; os steps seguem a ordem importação → relatório.
        return new JobBuilder(JOB_NAME, jobRepository)
                .listener(importacaoListener)
                .start(stepImportacao)
                .next(stepRelatorio)
                .build();
    }

    @Bean
    @StepScope
    public FlatFileItemReader<TransacaoCsv> leitorTransacoesCsv(
            @Value("#{jobParameters['arquivo']}") String arquivo) {
        // Normaliza o caminho recebido para que o restart encontre o mesmo arquivo.
        Path caminho = Path.of(arquivo).toAbsolutePath().normalize();

        FlatFileItemReader<TransacaoCsv> leitor = new FlatFileItemReader<>();
        leitor.setName("transacaoCsvReader");
        leitor.setResource(new PathResource(caminho));
        leitor.setEncoding(StandardCharsets.UTF_8.name());
        leitor.setLinesToSkip(1);
        leitor.setLineMapper(new TransacaoLineMapper());
        leitor.setStrict(true);
        // Salva o estado do reader para o restart retomar no último chunk confirmado.
        leitor.setSaveState(true);
        return leitor;
    }

    @Bean
    @StepScope
    public TransacaoItemProcessor processadorTransacoes(
            @Value("#{jobParameters['falharNaLinha']}") Long falharNaLinha,
            @Value("${app.importacao.falhar-na-linha-padrao:0}") long falharNaLinhaPadrao) {
        // O parâmetro do job tem prioridade sobre a propriedade; em restart ele pode ser omitido.
        long linhaDeFalha = falharNaLinha == null ? falharNaLinhaPadrao : falharNaLinha;
        return new TransacaoItemProcessor(linhaDeFalha);
    }

    @Bean
    @StepScope
    public ContabilizandoJdbcBatchItemWriter escritorTransacoes(
            DataSource dataSource,
            @Value("#{stepExecution.jobExecution.jobInstance.instanceId}") long jobInstanceId,
            @Value("#{stepExecution.jobExecutionId}") long jobExecutionId) {
        ContabilizandoJdbcBatchItemWriter escritor =
                new ContabilizandoJdbcBatchItemWriter(jobInstanceId, jobExecutionId);
        escritor.setDataSource(dataSource);
        escritor.setSql(SQL_INSERT);
        escritor.setItemSqlParameterSourceProvider(
                new TransacaoSqlParameterSourceProvider(jobInstanceId, jobExecutionId));
        // Um conflito de id_externo é resultado esperado, não erro de escrita.
        escritor.setAssertUpdates(false);
        return escritor;
    }

    @Bean
    @StepScope
    public LinhaRejeitadaSkipListener linhaRejeitadaSkipListener(
            JdbcTemplate jdbcTemplate,
            @Value("#{stepExecution.jobExecution.jobInstance.instanceId}") long jobInstanceId,
            @Value("#{stepExecution.jobExecutionId}") long jobExecutionId) {
        return new LinhaRejeitadaSkipListener(jdbcTemplate, jobInstanceId, jobExecutionId);
    }

    @Bean
    public SkipPolicy politicaSkip(@Value("${app.batch.skip-limit:100}") int limite) {
        // Somente erros de parse e de validação são puláveis; falhas simuladas interrompem o job.
        Map<Class<? extends Throwable>, Boolean> pulaveis = Map.of(
                FlatFileParseException.class, true,
                ValidacaoException.class, true);
        return new LimitCheckingItemSkipPolicy(limite, pulaveis);
    }

    @Bean
    public ImportacaoJobExecutionListener importacaoJobExecutionListener(JdbcTemplate jdbcTemplate) {
        return new ImportacaoJobExecutionListener(jdbcTemplate);
    }

    @Bean
    public MetricasStepExecutionListener metricasStepExecutionListener(
            MeterRegistry meterRegistry, JdbcTemplate jdbcTemplate) {
        return new MetricasStepExecutionListener(meterRegistry, jdbcTemplate);
    }

    @Bean("batchTaskExecutor")
    public ThreadPoolTaskExecutor batchTaskExecutor(
            @Value("${app.batch.threads:4}") int threads) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setQueueCapacity(threads * 4);
        executor.setThreadNamePrefix("batch-worker-");
        executor.initialize();
        return executor;
    }

    @Bean
    public Step stepImportarTransacoes(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FlatFileItemReader<TransacaoCsv> leitorCsv,
            TransacaoItemProcessor processador,
            ContabilizandoJdbcBatchItemWriter escritor,
            LinhaRejeitadaSkipListener skipListener,
            SkipPolicy politicaSkip,
            MetricasStepExecutionListener metricas,
            @Qualifier("batchTaskExecutor") TaskExecutor batchTaskExecutor,
            @Value("${app.batch.chunk-size:1000}") int tamanhoChunk,
            @Value("${app.batch.paralelo:false}") boolean paralelo) {
        SimpleStepBuilder<TransacaoCsv, Transacao> construtor = new StepBuilder(STEP_IMPORTAR, jobRepository)
                .<TransacaoCsv, Transacao>chunk(tamanhoChunk, transactionManager)
                .reader(paralelo ? leitorSincronizado(leitorCsv) : leitorCsv)
                .processor(processador)
                .writer(escritor);

        // Configura a política de skip e o listener que materializa as rejeições.
        FaultTolerantStepBuilder<TransacaoCsv, Transacao> tolerante = construtor.faultTolerant();
        tolerante.skipPolicy(politicaSkip);
        tolerante.listener(skipListener);
        tolerante.listener(metricas);

        // O modo paralelo é opcional e serve para comparar throughput.
        if (paralelo) {
            tolerante.taskExecutor(batchTaskExecutor);
        }

        return tolerante.build();
    }

    @Bean
    @StepScope
    public RelatorioConciliacaoTasklet relatorioConciliacaoTasklet(
            JdbcTemplate jdbcTemplate,
            @Value("#{jobParameters['arquivo']}") String arquivo,
            @Value("#{stepExecution.jobExecution.jobInstance.instanceId}") long jobInstanceId,
            @Value("#{stepExecution.jobExecutionId}") long jobExecutionId) {
        return new RelatorioConciliacaoTasklet(
                jdbcTemplate,
                Path.of(arquivo).toAbsolutePath().normalize(),
                jobInstanceId,
                jobExecutionId);
    }

    @Bean
    public Step stepGerarRelatorioConciliacao(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            RelatorioConciliacaoTasklet relatorioTasklet) {
        // O step de relatório roda somente depois que a importação termina com sucesso.
        return new StepBuilder(STEP_RELATORIO, jobRepository)
                .tasklet(relatorioTasklet, transactionManager)
                .build();
    }

    private SynchronizedItemStreamReader<TransacaoCsv> leitorSincronizado(
            FlatFileItemReader<TransacaoCsv> leitorCsv) {
        // O FlatFileItemReader não é thread-safe; o decorator serializa o read no modo paralelo.
        SynchronizedItemStreamReader<TransacaoCsv> sincronizado = new SynchronizedItemStreamReader<>();
        sincronizado.setDelegate(leitorCsv);
        return sincronizado;
    }
}
