package br.com.autosystem.consorcio;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class TipoLanceConverter implements AttributeConverter<TipoLance, String> {

    @Override
    public String convertToDatabaseColumn(TipoLance tipo) {
        return tipo == null ? null : tipo.getValor();
    }

    @Override
    public TipoLance convertToEntityAttribute(String valor) {
        return valor == null ? null : TipoLance.fromValor(valor);
    }
}
