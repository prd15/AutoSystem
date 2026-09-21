package br.com.autosystem.financeiro;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Forma de pagamento de um lancamento (diferente de FormaPagamentoVenda, que so tem
// avista/financiamento/consorcio). Minusculo no banco/JSON.
public enum FormaPagamento {
    PIX("pix"),
    TRANSFERENCIA("transferencia"),
    BOLETO("boleto"),
    CARTAO("cartao"),
    DINHEIRO("dinheiro"),
    FINANCIAMENTO("financiamento"),
    CONSORCIO("consorcio");

    private final String valor;

    FormaPagamento(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static FormaPagamento fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (FormaPagamento f : values()) {
            if (f.valor.equalsIgnoreCase(valor) || f.name().equalsIgnoreCase(valor)) {
                return f;
            }
        }
        throw new IllegalArgumentException("Forma de pagamento invalida: " + valor);
    }
}
