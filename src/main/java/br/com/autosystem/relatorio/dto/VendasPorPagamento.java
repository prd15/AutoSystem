package br.com.autosystem.relatorio.dto;

// Quantidade de vendas do periodo por forma de pagamento (avista, financiamento, consorcio).
public record VendasPorPagamento(
        String forma,
        long quantidade
) {
}
