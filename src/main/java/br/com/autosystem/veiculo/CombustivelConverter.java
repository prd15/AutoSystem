package br.com.autosystem.veiculo;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o combustivel em minusculo (coluna VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class CombustivelConverter implements AttributeConverter<Combustivel, String> {

    @Override
    public String convertToDatabaseColumn(Combustivel combustivel) {
        return combustivel == null ? null : combustivel.getValor();
    }

    @Override
    public Combustivel convertToEntityAttribute(String valor) {
        return valor == null ? null : Combustivel.fromValor(valor);
    }
}
