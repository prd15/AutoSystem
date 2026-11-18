package br.com.autosystem.parceiro;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o tipo em minusculo no banco (VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class TipoParceiroConverter implements AttributeConverter<TipoParceiro, String> {

    @Override
    public String convertToDatabaseColumn(TipoParceiro tipo) {
        return tipo == null ? null : tipo.getValor();
    }

    @Override
    public TipoParceiro convertToEntityAttribute(String valor) {
        return valor == null ? null : TipoParceiro.fromValor(valor);
    }
}
