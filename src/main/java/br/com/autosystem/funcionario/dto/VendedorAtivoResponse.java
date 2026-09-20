package br.com.autosystem.funcionario.dto;

import br.com.autosystem.funcionario.Funcionario;

import java.math.BigDecimal;

// View enxuta usada pela selecao de vendedor no registro de venda (store.vendedoresAtivos()).
public record VendedorAtivoResponse(Long id, String nome, BigDecimal comissao) {

    public static VendedorAtivoResponse from(Funcionario f) {
        return new VendedorAtivoResponse(f.getId(), f.getNome(), f.getComissao());
    }
}
