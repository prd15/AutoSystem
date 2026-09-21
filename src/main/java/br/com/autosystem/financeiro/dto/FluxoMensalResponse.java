package br.com.autosystem.financeiro.dto;

import java.math.BigDecimal;

// Fluxo de caixa mensal (store.fluxoPorMes): últimos meses, só pagos, com saldo acumulado.
public record FluxoMensalResponse(
        String mes,
        String rotulo,
        BigDecimal entradas,
        BigDecimal saidas,
        BigDecimal saldo,
        BigDecimal acumulado
) {
}
