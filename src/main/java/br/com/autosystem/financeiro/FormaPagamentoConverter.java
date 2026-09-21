package br.com.autosystem.financeiro;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class FormaPagamentoConverter implements AttributeConverter<FormaPagamento, String> {

    @Override
    public String convertToDatabaseColumn(FormaPagamento forma) {
        return forma == null ? null : forma.getValor();
    }

    @Override
    public FormaPagamento convertToEntityAttribute(String valor) {
        return valor == null ? null : FormaPagamento.fromValor(valor);
    }
}
