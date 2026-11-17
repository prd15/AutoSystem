package br.com.autosystem.reserva;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Situacao da reserva. Minusculo no banco/JSON. So "ativa" segura o veiculo; as outras sao finais:
// cancelada (pelo vendedor ou gerente), convertida (virou venda) e expirada (passou da validade).
public enum StatusReserva {
    ATIVA("ativa"),
    CANCELADA("cancelada"),
    CONVERTIDA("convertida"),
    EXPIRADA("expirada");

    private final String valor;

    StatusReserva(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static StatusReserva fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (StatusReserva s : values()) {
            if (s.valor.equalsIgnoreCase(valor) || s.name().equalsIgnoreCase(valor)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Status de reserva invalido: " + valor);
    }
}
