package br.com.autosystem.usuario;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Perfil de acesso do usuario. No banco e gravado em MAIUSCULO (@Enumerated(STRING) + CHECK);
// no JSON e minusculo (admin | gerente | vendedor), batendo com o front. @JsonValue/@JsonCreator
// so afetam a (de)serializacao JSON, nao a persistencia.
public enum Perfil {
    ADMIN("admin"),
    GERENTE("gerente"),
    VENDEDOR("vendedor");

    private final String valor;

    Perfil(String valor) {
        this.valor = valor;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    @JsonCreator
    public static Perfil fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (Perfil p : values()) {
            if (p.valor.equalsIgnoreCase(valor) || p.name().equalsIgnoreCase(valor)) {
                return p;
            }
        }
        throw new IllegalArgumentException("Perfil invalido: " + valor);
    }
}
