package br.com.autosystem.consorcio;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class StatusConsorcioConverter implements AttributeConverter<StatusConsorcio, String> {

    @Override
    public String convertToDatabaseColumn(StatusConsorcio status) {
        return status == null ? null : status.getValor();
    }

    @Override
    public StatusConsorcio convertToEntityAttribute(String valor) {
        return valor == null ? null : StatusConsorcio.fromValor(valor);
    }
}
