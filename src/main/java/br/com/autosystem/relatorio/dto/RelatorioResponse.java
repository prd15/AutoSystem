package br.com.autosystem.relatorio.dto;

import java.math.BigDecimal;
import java.util.List;

// Os numeros da tela de Relatorios (relatorios-page.tsx). JSON em snake_case. Vendas, faturamento,
// ticket, ranking e formas de pagamento respeitam o periodo; o estoque e sempre o atual da loja.
public record RelatorioResponse(
        long vendas,
        BigDecimal faturamento,
        BigDecimal ticketMedio,
        long veiculosEmEstoque,
        BigDecimal valorEstoque,
        List<RankingVendedor> ranking,
        List<VendasPorPagamento> porPagamento
) {
}
