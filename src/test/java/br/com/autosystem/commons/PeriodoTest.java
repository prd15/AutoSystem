package br.com.autosystem.commons;

import br.com.autosystem.commons.exception.ValidacaoException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PeriodoTest {

    private static final LocalDate DIA = LocalDate.of(2026, 10, 10);

    @Test
    void semLimiteOuComDatasEmOrdem_passa() {
        assertThatCode(() -> Periodo.exigirValido(null, null)).doesNotThrowAnyException();
        assertThatCode(() -> Periodo.exigirValido(DIA, null)).doesNotThrowAnyException();
        assertThatCode(() -> Periodo.exigirValido(null, DIA)).doesNotThrowAnyException();
        assertThatCode(() -> Periodo.exigirValido(DIA, DIA)).doesNotThrowAnyException();
        assertThatCode(() -> Periodo.exigirValido(DIA, DIA.plusDays(1))).doesNotThrowAnyException();
    }

    @Test
    void dataInicialDepoisDaFinal_recusaNoCampoAte_comAMensagemNoErro() {
        String mensagem = "A data final não pode ser anterior à data inicial.";
        assertThatThrownBy(() -> Periodo.exigirValido(DIA.plusDays(1), DIA))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage(mensagem)
                .extracting(e -> ((ValidacaoException) e).getCampos())
                .isEqualTo(Map.of("ate", mensagem));
    }
}
