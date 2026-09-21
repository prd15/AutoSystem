package br.com.autosystem.funcionario;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Situacao do funcionario. Valor minusculo no banco/JSON (ativo/inativo); nao ha exclusao,
// desligar um funcionario e mudar o status para 'inativo'.
public enum StatusFuncionario {
    ATIVO("ativo"),
    INATIVO("inativo");

    private final String valor;

    StatusFuncionario(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static StatusFuncionario fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (StatusFuncionario s : values()) {
            if (s.valor.equalsIgnoreCase(valor) || s.name().equalsIgnoreCase(valor)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Status invalido: " + valor);
    }
}
