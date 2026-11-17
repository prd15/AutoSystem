package br.com.autosystem.consorcio;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Set;

// Situacao da cota, acompanhada pela loja so ate a 1a parcela (V18): em_analise -> aguardando_primeira_parcela
// -> ativo (1a parcela paga; a cota segue com a administradora) -> contemplado (informado pela administradora),
// ou cancelado. "encerrado" e a cota usada numa venda: final (nao se altera nem se exclui). Minusculo no
// banco/JSON.
public enum StatusConsorcio {
    EM_ANALISE("em_analise"),
    AGUARDANDO_PRIMEIRA_PARCELA("aguardando_primeira_parcela"),
    ATIVO("ativo"),
    CONTEMPLADO("contemplado"),
    CANCELADO("cancelado"),
    ENCERRADO("encerrado");

    // Com que situacao a cota pode nascer.
    public static final Set<StatusConsorcio> INICIAIS = Set.of(EM_ANALISE, AGUARDANDO_PRIMEIRA_PARCELA);
    // Antes da 1a parcela confirmada a cota circula entre estas (inclusive volta do cancelamento).
    public static final Set<StatusConsorcio> ANTES_DA_PRIMEIRA_PARCELA =
            Set.of(EM_ANALISE, AGUARDANDO_PRIMEIRA_PARCELA, CANCELADO);
    // Com a 1a parcela confirmada (ou a carta ja usada).
    public static final Set<StatusConsorcio> PRIMEIRA_PARCELA_CONFIRMADA = Set.of(ATIVO, CONTEMPLADO, ENCERRADO);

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
