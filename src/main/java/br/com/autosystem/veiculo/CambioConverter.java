package br.com.autosystem.veiculo;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o cambio em minusculo (coluna VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class CambioConverter implements AttributeConverter<Cambio, String> {

    @Override
    public String convertToDatabaseColumn(Cambio cambio) {
        return cambio == null ? null : cambio.getValor();
    }

    @Override
    public Cambio convertToEntityAttribute(String valor) {
        return valor == null ? null : Cambio.fromValor(valor);
    }
}
