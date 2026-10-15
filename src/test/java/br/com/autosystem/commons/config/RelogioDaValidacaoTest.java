package br.com.autosystem.commons.config;

import br.com.autosystem.commons.Fuso;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.dto.VendaComFinanciamentoRequest;
import br.com.autosystem.venda.dto.VendaRequest;
import jakarta.validation.Configuration;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// "A data da venda nao pode ser futura" tem de usar o hoje da aplicacao (America/Sao_Paulo), nao o
// da JVM. O instante dos testes foi escolhido de proposito: 22h de 03/10 em Brasilia, que ja e
// 01h de 04/10 em UTC.
class RelogioDaValidacaoTest {

    private static final Instant NOITE_EM_BRASILIA = Instant.parse("2026-10-04T01:00:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 3);
    private static final LocalDate AMANHA = LocalDate.of(2026, 10, 4);

    // Validador montado como o Spring Boot monta: a configuracao padrao mais o customizador do AppConfig.
    private static Validator validadorCom(Clock relogio) {
        Configuration<?> configuracao = Validation.byDefaultProvider().configure();
        new AppConfig().relogioDaValidacao(relogio).customize(configuracao);
        return configuracao.buildValidatorFactory().getValidator();
    }

    private static VendaRequest vendaEm(LocalDate data) {
        return new VendaRequest(1L, 2L, null, "Alan Ferreira", new BigDecimal("95000.00"), data,
                FormaPagamentoVenda.AVISTA, null, null, null);
    }

    @Test
    void comORelogioDaAplicacao_vendaDatadaDeAmanhaERecusada() {
        Validator validador = validadorCom(Clock.fixed(NOITE_EM_BRASILIA, Fuso.PADRAO));

        assertThat(validador.validate(vendaEm(AMANHA)))
                .extracting(v -> v.getPropertyPath().toString(), v -> v.getMessage())
                .containsExactly(tuple("dataVenda", "A data da venda não pode ser futura"));
    }

    @Test
    void comORelogioDaAplicacao_vendaDeHojeEDeOntemPassam() {
        Validator validador = validadorCom(Clock.fixed(NOITE_EM_BRASILIA, Fuso.PADRAO));

        assertThat(validador.validate(vendaEm(HOJE))).isEmpty();
        assertThat(validador.validate(vendaEm(HOJE.minusDays(1)))).isEmpty();
    }

    // O defeito que o customizador evita: num servidor em UTC o relogio padrao da validacao ja
    // estaria no dia seguinte, e a venda datada de amanha passaria como "nao futura".
    @Test
    void comRelogioEmUtc_aVendaDeAmanhaPassaria() {
        Validator validador = validadorCom(Clock.fixed(NOITE_EM_BRASILIA, ZoneOffset.UTC));

        assertThat(validador.validate(vendaEm(AMANHA))).isEmpty();
    }

    // A mesma regra vale para a venda com financiamento novo.
    @Test
    void vendaComFinanciamento_usaOMesmoRelogio() {
        Validator validador = validadorCom(Clock.fixed(NOITE_EM_BRASILIA, Fuso.PADRAO));
        var corpo = new VendaComFinanciamentoRequest(1L, 2L, null, "Alan Ferreira", new BigDecimal("95000.00"),
                AMANHA, null, null);

        assertThat(validador.validate(corpo))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("dataVenda");
    }
}
