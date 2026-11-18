package br.com.autosystem.commons;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class AtrasoPrimeiraParcelaTest {

    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 10);

    @Test
    void aguardandoComVencimentoPassado_contaOsDias() {
        assertThat(AtrasoPrimeiraParcela.dias(true, VENCIMENTO, VENCIMENTO.plusDays(7))).isEqualTo(7);
    }

    @Test
    void noDiaDoVencimento_aindaNaoEstaEmAtraso() {
        assertThat(AtrasoPrimeiraParcela.dias(true, VENCIMENTO, VENCIMENTO)).isZero();
    }

    @Test
    void quemNaoAguardaAPrimeiraParcela_nuncaEstaEmAtraso() {
        assertThat(AtrasoPrimeiraParcela.dias(false, VENCIMENTO, VENCIMENTO.plusDays(30))).isZero();
    }
}
