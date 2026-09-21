package br.com.autosystem.funcionario;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Grava o status em minusculo no banco (coluna VARCHAR + CHECK) e reconverte para o enum.
@Converter
public class StatusFuncionarioConverter implements AttributeConverter<StatusFuncionario, String> {

    @Override
    public String convertToDatabaseColumn(StatusFuncionario status) {
        return status == null ? null : status.getValor();
    }

    @Override
    public StatusFuncionario convertToEntityAttribute(String valor) {
        return valor == null ? null : StatusFuncionario.fromValor(valor);
    }
}
