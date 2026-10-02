package br.com.autosystem.relatorio.dto;

import java.math.BigDecimal;

// Uma linha do ranking: vendas do funcionario (cargo vendedor) no periodo, casadas por
// vendas.vendedor_id. comissao e o percentual cadastrado no funcionario, nao um valor em reais.
public record RankingVendedor(
        Long vendedorId,
        String nome,
        long quantidade,
        BigDecimal total,
        BigDecimal comissao
) {
}
