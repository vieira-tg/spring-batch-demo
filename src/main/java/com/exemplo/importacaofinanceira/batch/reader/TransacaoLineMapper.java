package com.exemplo.importacaofinanceira.batch.reader;

import com.exemplo.importacaofinanceira.dominio.TransacaoCsv;
import org.springframework.batch.item.file.LineMapper;
import org.springframework.batch.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.item.file.transform.FieldSet;

/**
 * Tokeniza a linha do CSV e delega o mapeamento a um {@link TransacaoFieldSetMapper} explícito.
 * Também anexa o número da linha e o conteúdo bruto, necessários para a tabela de rejeições.
 */
public class TransacaoLineMapper implements LineMapper<TransacaoCsv> {

    private final DelimitedLineTokenizer tokenizer;
    private final TransacaoFieldSetMapper fieldSetMapper;

    public TransacaoLineMapper() {
        this.tokenizer = new DelimitedLineTokenizer();
        // Define o delimitador, o caractere de aspas e a ordem oficial das colunas.
        this.tokenizer.setDelimiter(",");
        this.tokenizer.setQuoteCharacter('"');
        this.tokenizer.setNames("id_externo", "conta", "data", "valor", "categoria", "descricao");
        this.fieldSetMapper = new TransacaoFieldSetMapper();
    }

    @Override
    public TransacaoCsv mapLine(String linha, int numeroLinha) {
        // Tokeniza a linha física recebida pelo reader.
        FieldSet campos = tokenizer.tokenize(linha);

        // Mapeia as colunas com o FieldSetMapper explícito.
        TransacaoCsv parcial = fieldSetMapper.mapFieldSet(campos);

        // Reconstrói o DTO com rastreabilidade da linha para skips e relatório.
        return new TransacaoCsv(
                parcial.idExterno(),
                parcial.conta(),
                parcial.data(),
                parcial.valor(),
                parcial.categoria(),
                parcial.descricao(),
                numeroLinha,
                linha);
    }
}
