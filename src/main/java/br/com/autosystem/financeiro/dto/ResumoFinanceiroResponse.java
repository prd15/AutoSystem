package br.com.autosystem.financeiro.dto;

import java.math.BigDecimal;

// Resumo do fluxo de caixa (store.resumoFinanceiro). Assimetria proposital: entradas/saidas e
// previsto_* olham o periodo; a_receber/a_pagar/atrasados/pendentes olham TODOS os pendentes.
public record ResumoFinanceiroResponse(
        BigDecimal entradas,
        BigDecimal saidas,
        BigDecimal saldo,
        BigDecimal aReceber,
        BigDecimal aPagar,
        long atrasados,
        long pendentes,
        BigDecimal previstoEntradas,
        BigDecimal previstoSaidas
) {
}
