package br.com.autosystem.funcionario;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Cargo do funcionario. No banco e no JSON o valor e minusculo (batendo com o front, store.ts,
// e com o CHECK da migration); no Java o nome e maiusculo.
public enum Cargo {
    GERENTE("gerente"),
    VENDEDOR("vendedor"),
    FINANCEIRO("financeiro"),
    ADMINISTRATIVO("administrativo"),
    MECANICO("mecanico");

    private final String valor;

    Cargo(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static Cargo fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (Cargo c : values()) {
            if (c.valor.equalsIgnoreCase(valor) || c.name().equalsIgnoreCase(valor)) {
                return c;
            }
        }
        throw new IllegalArgumentException("Cargo invalido: " + valor);
    }
}
