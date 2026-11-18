package br.com.autosystem.commons;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DescontoPrimeiraParcelaTest {

    private static final BigDecimal PARCELA = new BigDecimal("2773.25");
    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 12, 10);

    @Test
    void valor_eOPercentualDaParcela_comDuasCasas() {
        // 2.773,25 × 5% = 138,6625 -> 138,66
        assertThat(DescontoPrimeiraParcela.valor(PARCELA, new BigDecimal("5.00"))).isEqualByComparingTo("138.66");
        assertThat(DescontoPrimeiraParcela.parcelaComDesconto(PARCELA, new BigDecimal("5.00")))
                .isEqualByComparingTo("2634.59");
    }

    @Test
    void naConfirmacao_pagaAteOVencimento_inclusive_temDesconto() {
        assertThat(DescontoPrimeiraParcela.naConfirmacao(PARCELA, new BigDecimal("5.00"), VENCIMENTO, VENCIMENTO))
                .isEqualByComparingTo("138.66");
        assertThat(DescontoPrimeiraParcela.naConfirmacao(PARCELA, new BigDecimal("5.00"), VENCIMENTO,
                VENCIMENTO.minusDays(3))).isEqualByComparingTo("138.66");
    }

    @Test
    void naConfirmacao_pagaDepoisDoVencimento_semDesconto() {
        assertThat(DescontoPrimeiraParcela.naConfirmacao(PARCELA, new BigDecimal("5.00"), VENCIMENTO,
                VENCIMENTO.plusDays(1))).isEqualByComparingTo("0.00");
    }

    @Test
    void percentualZero_naoDaDesconto() {
        assertThat(DescontoPrimeiraParcela.naConfirmacao(PARCELA, BigDecimal.ZERO, VENCIMENTO, VENCIMENTO))
                .isEqualByComparingTo("0.00");
    }
}
