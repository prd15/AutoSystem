package br.com.autosystem.financeiro.dto;

import br.com.autosystem.financeiro.CategoriaLancamento;

import java.math.BigDecimal;

// Saídas pagas do período agrupadas por categoria (store.saidasPorCategoria), valor desc.
public record SaidaPorCategoriaResponse(CategoriaLancamento categoria, BigDecimal valor) {
}
