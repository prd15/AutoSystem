package br.com.autosystem.financiamento;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Set;

// Situacao do contrato. Minusculo no banco/JSON. "quitado" so chega pela ultima parcela paga;
// quitado e cancelado sao finais (o contrato nao muda mais de status).
public enum StatusFinanciamento {
    EM_ANALISE("em_analise"),
    APROVADO("aprovado"),
    ATIVO("ativo"),
    QUITADO("quitado"),
    CANCELADO("cancelado");

    // Situacoes com que um contrato pode nascer (store.criarFinanciamento / financiamento-sheet).
    public static final Set<StatusFinanciamento> INICIAIS = Set.of(EM_ANALISE, APROVADO, ATIVO);

    private final String valor;

    StatusFinanciamento(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    public boolean isFinal() {
        return this == QUITADO || this == CANCELADO;
    }

    @JsonCreator
    public static StatusFinanciamento fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (StatusFinanciamento s : values()) {
            if (s.valor.equalsIgnoreCase(valor) || s.name().equalsIgnoreCase(valor)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Status de financiamento invalido: " + valor);
    }
}
