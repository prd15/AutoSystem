package br.com.autosystem.financiamento.dto;

import java.math.BigDecimal;
import java.util.List;

// Resultado da simulação pela Tabela Price, no formato do SimulacaoDTO do front (tipos.ts) e com as
// mesmas contas de lib/financeiro.ts#simular. cet_anual é fração ((1 + i)^12 − 1); tabela traz todas
// as parcelas (a tela mostra as primeiras).
public record SimulacaoResponse(
        BigDecimal financiado,
        BigDecimal parcela,
        BigDecimal total,
        BigDecimal juros,
        BigDecimal cetAnual,
        // Desconto da 1a parcela das Configuracoes (%) e a 1a parcela com ele, se paga ate o vencimento.
        BigDecimal descontoPrimeiraParcela,
        BigDecimal primeiraParcelaComDesconto,
        List<Linha> tabela
) {
    public record Linha(int n, BigDecimal parcela, BigDecimal juros, BigDecimal amortizacao, BigDecimal saldo) {
    }
}
