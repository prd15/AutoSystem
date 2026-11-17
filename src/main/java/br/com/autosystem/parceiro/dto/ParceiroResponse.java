package br.com.autosystem.parceiro.dto;

import br.com.autosystem.parceiro.Parceiro;
import br.com.autosystem.parceiro.TipoParceiro;

// Saida em snake_case. cnpj sem mascara (14 caracteres) ou null.
public record ParceiroResponse(Long id, String nome, TipoParceiro tipo, String cnpj, boolean ativo) {

    public static ParceiroResponse from(Parceiro p) {
        return new ParceiroResponse(p.getId(), p.getNome(), p.getTipo(), p.getCnpj(), p.isAtivo());
    }
}
