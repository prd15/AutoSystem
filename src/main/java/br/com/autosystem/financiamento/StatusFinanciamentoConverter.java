package br.com.autosystem.financiamento;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o status em minusculo no banco (VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class StatusFinanciamentoConverter implements AttributeConverter<StatusFinanciamento, String> {

    @Override
    public String convertToDatabaseColumn(StatusFinanciamento status) {
        return status == null ? null : status.getValor();
    }

    @Override
    public StatusFinanciamento convertToEntityAttribute(String valor) {
        return valor == null ? null : StatusFinanciamento.fromValor(valor);
    }
}
