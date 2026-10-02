package br.com.autosystem.financeiro;

import java.math.BigDecimal;
import java.time.LocalDate;

// O que o caixa precisa saber de uma venda para gerar a entrada e a comissao (card D1). Fica no
// financeiro, e nao recebe a entidade Venda, para o pacote de financeiro nao depender do de vendas.
// comissaoPercentual: percentual cadastrado no vendedor (1.50 = 1,5%).
public record VendaNoCaixa(
        Long vendaId,
        Long veiculoId,
        String marca,
        String modelo,
        BigDecimal valorVenda,
        LocalDate dataVenda,
        FormaPagamento forma,
        Long vendedorId,
        String nomeVendedor,
        BigDecimal comissaoPercentual
) {
}
