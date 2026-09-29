package br.com.autosystem.consorcio;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Set;

// Situacao da cota. Minusculo no banco/JSON. "encerrado" e final (nao se altera nem se exclui).
public enum StatusConsorcio {
    EM_ANALISE("em_analise"),
    ATIVO("ativo"),
    CONTEMPLADO("contemplado"),
    CANCELADO("cancelado"),
    ENCERRADO("encerrado");

    // Com que situacao a cota pode nascer, e para quais pode ser editada (a edicao aceita tambem
    // o cancelamento). "encerrado" nao se escolhe por aqui.
    public static final Set<StatusConsorcio> INICIAIS = Set.of(EM_ANALISE, ATIVO, CONTEMPLADO);
    public static final Set<StatusConsorcio> EDITAVEIS = Set.of(EM_ANALISE, ATIVO, CONTEMPLADO, CANCELADO);

    private final String valor;

    StatusConsorcio(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static StatusConsorcio fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (StatusConsorcio s : values()) {
            if (s.valor.equalsIgnoreCase(valor) || s.name().equalsIgnoreCase(valor)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Status de consorcio invalido: " + valor);
    }
}
