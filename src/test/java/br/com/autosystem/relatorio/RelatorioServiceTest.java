package br.com.autosystem.relatorio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RelatorioServiceTest {

    @Test
    void ticketMedio_semVenda_eZero() {
        assertThat(RelatorioService.ticketMedio(BigDecimal.ZERO, 0)).isEqualByComparingTo("0").hasScaleOf(2);
    }

    @Test
    void ticketMedio_divideEArredondaHalfUp() {
        assertThat(RelatorioService.ticketMedio(new BigDecimal("300.01"), 3)).isEqualByComparingTo("100.00");
        assertThat(RelatorioService.ticketMedio(new BigDecimal("200.01"), 2)).isEqualByComparingTo("100.01");
    }
}
