package br.com.autosystem.financiamento;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Set;

// Situacao do contrato, acompanhado pela loja so ate a 1a parcela (V18): em_analise -> aprovado ->
// aguardando_primeira_parcela -> primeira_parcela_paga, ou cancelado. Depois da 1a parcela a divida e entre o
// cliente e o banco. primeira_parcela_paga so vem da confirmacao; ela e cancelado sao finais. Minusculo no
// banco/JSON.
public enum StatusFinanciamento {
    EM_ANALISE("em_analise"),
    APROVADO("aprovado"),
    AGUARDANDO_PRIMEIRA_PARCELA("aguardando_primeira_parcela"),
    PRIMEIRA_PARCELA_PAGA("primeira_parcela_paga"),
    CANCELADO("cancelado");

    // Situacoes com que um contrato pode nascer.
    public static final Set<StatusFinanciamento> INICIAIS = Set.of(EM_ANALISE, APROVADO, AGUARDANDO_PRIMEIRA_PARCELA);

    private final String valor;

    StatusFinanciamento(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    public boolean isFinal() {
        return this == PRIMEIRA_PARCELA_PAGA || this == CANCELADO;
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
