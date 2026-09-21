package br.com.autosystem.financeiro;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class StatusLancamentoConverter implements AttributeConverter<StatusLancamento, String> {

    @Override
    public String convertToDatabaseColumn(StatusLancamento status) {
        return status == null ? null : status.getValor();
    }

    @Override
    public StatusLancamento convertToEntityAttribute(String valor) {
        return valor == null ? null : StatusLancamento.fromValor(valor);
    }
}
