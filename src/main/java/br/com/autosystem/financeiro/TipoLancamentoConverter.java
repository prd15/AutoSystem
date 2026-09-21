package br.com.autosystem.financeiro;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o tipo em minusculo no banco (VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class TipoLancamentoConverter implements AttributeConverter<TipoLancamento, String> {

    @Override
    public String convertToDatabaseColumn(TipoLancamento tipo) {
        return tipo == null ? null : tipo.getValor();
    }

    @Override
    public TipoLancamento convertToEntityAttribute(String valor) {
        return valor == null ? null : TipoLancamento.fromValor(valor);
    }
}
