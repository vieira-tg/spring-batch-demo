package com.exemplo.importacaofinanceira.batch.reader;

import com.exemplo.importacaofinanceira.dominio.TransacaoCsv;
import org.springframework.batch.item.file.mapping.FieldSetMapper;
import org.springframework.batch.item.file.transform.FieldSet;

/**
 * Mapeamento explícito das seis colunas do CSV para o DTO de entrada.
 * Nenhuma conversão de negócio ocorre aqui: valores inválidos são tratados no processor.
 */
public class TransacaoFieldSetMapper implements FieldSetMapper<TransacaoCsv> {

    @Override
    public TransacaoCsv mapFieldSet(FieldSet fieldSet) {
        // Lê cada coluna pelo nome declarado no tokenizer, preservando o valor bruto.
        String idExterno = fieldSet.readRawString("id_externo");
        String conta = fieldSet.readRawString("conta");
        String data = fieldSet.readRawString("data");
        String valor = fieldSet.readRawString("valor");
        String categoria = fieldSet.readRawString("categoria");
        String descricao = fieldSet.readRawString("descricao");

        // O número da linha e o conteúdo bruto são anexados pelo TransacaoLineMapper.
        return new TransacaoCsv(idExterno, conta, data, valor, categoria, descricao, 0L, null);
    }
}
