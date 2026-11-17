package br.com.autosystem.financiamento;

import br.com.autosystem.commons.DescontoPrimeiraParcela;
import br.com.autosystem.financiamento.dto.SimulacaoResponse;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static br.com.autosystem.commons.Dinheiro.dinheiro;

// Contas da Tabela Price, as mesmas do front (store.parcelaPrice e lib/financeiro.ts#simular), em
// BigDecimal: calcula com precisão alta e só arredonda (2 casas, HALF_UP) o que é dinheiro na saída.
final class TabelaPrice {

    private static final MathContext MC = MathContext.DECIMAL128;

    private TabelaPrice() {
    }

    // Parcela sem arredondar: P·i / (1 − (1+i)^−n); taxa zero -> P / n.
    static BigDecimal parcela(BigDecimal principal, BigDecimal taxa, int n) {
        if (n <= 0) {
            return BigDecimal.ZERO;
        }
        if (taxa.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(n), MC);
        }
        BigDecimal fator = BigDecimal.ONE.add(taxa).pow(n, MC);                          // (1+i)^n
        BigDecimal descontado = BigDecimal.ONE.subtract(BigDecimal.ONE.divide(fator, MC)); // 1 − (1+i)^−n
        return principal.multiply(taxa, MC).divide(descontado, MC);
    }

    // Parcela e total gravados no contrato (store.criarFinanciamento): parcela arredondada e
    // total = parcela arredondada × n, também arredondado.
    static BigDecimal parcelaDoContrato(BigDecimal principal, BigDecimal taxa, int n) {
        return dinheiro(parcela(principal, taxa, n));
    }

    static BigDecimal totalDoContrato(BigDecimal parcelaDoContrato, int n) {
        return dinheiro(parcelaDoContrato.multiply(BigDecimal.valueOf(n)));
    }

    // lib/financeiro.ts#simular: financiado = max(0, valor − entrada); tabela linha a linha com a
    // parcela exata; saldo nunca negativo; CET ≈ (1+i)^12 − 1. Total e juros saem da parcela do
    // contrato (arredondada × n), para a simulação mostrar o mesmo total que o contrato grava
    // (QA #53). Juros = total − financiado, nunca negativo (taxa 0 pode perder centavos no arredondamento).
    static SimulacaoResponse simular(BigDecimal valorVeiculo, BigDecimal entrada, int n, BigDecimal taxa,
                                     BigDecimal descontoPrimeiraParcela) {
        BigDecimal financiado = valorVeiculo.subtract(entrada).max(BigDecimal.ZERO);
        BigDecimal parcela = parcela(financiado, taxa, n);

        List<SimulacaoResponse.Linha> tabela = new ArrayList<>(n);
        BigDecimal saldo = financiado;
        for (int k = 1; k <= n; k++) {
            BigDecimal juros = saldo.multiply(taxa, MC);
            BigDecimal amortizacao = parcela.subtract(juros, MC);
            saldo = saldo.subtract(amortizacao, MC).max(BigDecimal.ZERO);
            tabela.add(new SimulacaoResponse.Linha(k, dinheiro(parcela), dinheiro(juros), dinheiro(amortizacao), dinheiro(saldo)));
        }

        BigDecimal parcelaDoContrato = dinheiro(parcela);
        BigDecimal total = totalDoContrato(parcelaDoContrato, n);
        BigDecimal juros = total.subtract(financiado).max(BigDecimal.ZERO);
        BigDecimal cetAnual = BigDecimal.ONE.add(taxa).pow(12, MC).subtract(BigDecimal.ONE);
        return new SimulacaoResponse(dinheiro(financiado), parcelaDoContrato, total,
                dinheiro(juros), cetAnual.setScale(6, RoundingMode.HALF_UP), descontoPrimeiraParcela,
                DescontoPrimeiraParcela.parcelaComDesconto(parcelaDoContrato, descontoPrimeiraParcela), tabela);
    }
}
