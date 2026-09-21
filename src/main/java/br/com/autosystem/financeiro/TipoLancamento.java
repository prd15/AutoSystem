package br.com.autosystem.financeiro;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Natureza do lancamento no fluxo de caixa. Minusculo no banco/JSON (entrada|saida).
public enum TipoLancamento {
    ENTRADA("entrada"),
    SAIDA("saida");

    private final String valor;

    TipoLancamento(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static TipoLancamento fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (TipoLancamento t : values()) {
            if (t.valor.equalsIgnoreCase(valor) || t.name().equalsIgnoreCase(valor)) {
                return t;
            }
        }
        throw new IllegalArgumentException("Tipo de lancamento invalido: " + valor);
    }
}
