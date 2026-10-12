package br.com.autosystem.consorcio;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Tipo de lance da cota (TipoLanceConsorcio do front). Minusculo no banco/JSON.
//   - livre: o cliente oferta o valor que quiser, pago com recursos proprios;
//   - fixo: percentual da carta definido pelo grupo (o servidor calcula o valor);
//   - embutido: sai da propria carta, ate o teto do grupo, e reduz o credito disponivel.
public enum TipoLance {
    SEM_LANCE("sem_lance"),
    LIVRE("livre"),
    FIXO("fixo"),
    EMBUTIDO("embutido");

    private final String valor;

    TipoLance(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static TipoLance fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (TipoLance t : values()) {
            if (t.valor.equalsIgnoreCase(valor) || t.name().equalsIgnoreCase(valor)) {
                return t;
            }
        }
        throw new IllegalArgumentException("Tipo de lance invalido: " + valor);
    }
}
