package br.com.autosystem.parceiro;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Banco financia; administradora administra o consorcio. Minusculo no banco/JSON. As mensagens ficam aqui
// para sair com o genero certo ("o banco ... inativo", "a administradora ... inativa").
public enum TipoParceiro {
    BANCO("banco", "o banco parceiro", "um banco parceiro cadastrado", "Já existe um banco parceiro com este nome.",
            "O banco %s está inativo e não pode ser usado em contratos novos."),
    ADMINISTRADORA("administradora", "a administradora parceira", "uma administradora parceira cadastrada",
            "Já existe uma administradora parceira com este nome.",
            "A administradora %s está inativa e não pode ser usada em cotas novas.");

    private final String valor;
    private final String definido;
    private final String cadastrado;
    private final String nomeRepetido;
    private final String inativo;

    TipoParceiro(String valor, String definido, String cadastrado, String nomeRepetido, String inativo) {
        this.valor = valor;
        this.definido = definido;
        this.cadastrado = cadastrado;
        this.nomeRepetido = nomeRepetido;
        this.inativo = inativo;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    public String selecione() {
        return "Selecione " + definido + ".";
    }

    public String selecioneCadastrado() {
        return "Selecione " + cadastrado + ".";
    }

    public String nomeRepetido() {
        return nomeRepetido;
    }

    public String inativo(String nome) {
        return inativo.formatted(nome);
    }

    @JsonCreator
    public static TipoParceiro fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (TipoParceiro t : values()) {
            if (t.valor.equalsIgnoreCase(valor) || t.name().equalsIgnoreCase(valor)) {
                return t;
            }
        }
        throw new IllegalArgumentException("Tipo de parceiro invalido: " + valor);
    }
}
