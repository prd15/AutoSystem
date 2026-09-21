package br.com.autosystem.financeiro;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Situacao de pagamento. Minusculo no banco/JSON (pago|pendente). "atrasado" NAO e status
// gravado: e derivado (pendente com vencimento < hoje) na consulta.
public enum StatusLancamento {
    PAGO("pago"),
    PENDENTE("pendente");

    private final String valor;

    StatusLancamento(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static StatusLancamento fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (StatusLancamento s : values()) {
            if (s.valor.equalsIgnoreCase(valor) || s.name().equalsIgnoreCase(valor)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Status de lancamento invalido: " + valor);
    }
}
