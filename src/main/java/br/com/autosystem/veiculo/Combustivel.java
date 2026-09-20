package br.com.autosystem.veiculo;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Tipo de combustivel. No banco e no JSON o valor e minusculo, batendo com o front (store.ts)
// e com o CHECK da migration. No Java o nome e maiusculo.
public enum Combustivel {
    GASOLINA("gasolina"),
    ETANOL("etanol"),
    FLEX("flex"),
    DIESEL("diesel"),
    HIBRIDO("hibrido"),
    ELETRICO("eletrico");

    private final String valor;

    Combustivel(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static Combustivel fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (Combustivel c : values()) {
            if (c.valor.equalsIgnoreCase(valor) || c.name().equalsIgnoreCase(valor)) {
                return c;
            }
        }
        throw new IllegalArgumentException("Combustivel invalido: " + valor);
    }
}
