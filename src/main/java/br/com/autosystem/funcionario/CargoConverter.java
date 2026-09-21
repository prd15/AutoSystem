package br.com.autosystem.funcionario;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o cargo em minusculo no banco (coluna VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class CargoConverter implements AttributeConverter<Cargo, String> {

    @Override
    public String convertToDatabaseColumn(Cargo cargo) {
        return cargo == null ? null : cargo.getValor();
    }

    @Override
    public Cargo convertToEntityAttribute(String valor) {
        return valor == null ? null : Cargo.fromValor(valor);
    }
}
