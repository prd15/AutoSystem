package br.com.autosystem.veiculo;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Tipo de cambio. No banco e no JSON o valor e minusculo, batendo com o front (store.ts)
// e com o CHECK da migration. No Java o nome e maiusculo.
public enum Cambio {
    MANUAL("manual"),
    AUTOMATICO("automatico"),
    AUTOMATIZADO("automatizado"),
    CVT("cvt");

    private final String valor;

    Cambio(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static Cambio fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (Cambio c : values()) {
            if (c.valor.equalsIgnoreCase(valor) || c.name().equalsIgnoreCase(valor)) {
                return c;
            }
        }
        throw new IllegalArgumentException("Cambio invalido: " + valor);
    }
}
