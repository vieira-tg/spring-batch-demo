package com.exemplo.importacaofinanceira.batch.writer;

import com.exemplo.importacaofinanceira.dominio.Transacao;
import org.springframework.batch.item.database.ItemSqlParameterSourceProvider;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

/**
 * Fornece os parâmetros nomeados do insert em lote.
 * Os identificadores da execução são injetados pelo writer, mantendo o processor independente de infraestrutura.
 */
public class TransacaoSqlParameterSourceProvider implements ItemSqlParameterSourceProvider<Transacao> {

    private final long jobInstanceId;
    private final long jobExecutionId;

    public TransacaoSqlParameterSourceProvider(long jobInstanceId, long jobExecutionId) {
        this.jobInstanceId = jobInstanceId;
        this.jobExecutionId = jobExecutionId;
    }

    @Override
    public SqlParameterSource createSqlParameterSource(Transacao item) {
        // Monta explicitamente cada parâmetro esperado pelo SQL do writer.
        MapSqlParameterSource parametros = new MapSqlParameterSource();
        parametros.addValue("idExterno", item.idExterno());
        parametros.addValue("conta", item.conta());
        parametros.addValue("data", item.data());
        parametros.addValue("valor", item.valor());
        parametros.addValue("categoria", item.categoria().name());
        parametros.addValue("descricao", item.descricao());
        parametros.addValue("numeroLinha", item.numeroLinha());
        parametros.addValue("jobInstanceId", jobInstanceId);
        parametros.addValue("jobExecutionId", jobExecutionId);
        return parametros;
    }
}
