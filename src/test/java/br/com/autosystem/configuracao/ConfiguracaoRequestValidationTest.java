package br.com.autosystem.configuracao;

import br.com.autosystem.configuracao.dto.ConfiguracaoRequest;
import br.com.autosystem.configuracao.dto.ConfiguracaoRequest.Comercial;
import br.com.autosystem.configuracao.dto.ConfiguracaoRequest.Concessionaria;
import br.com.autosystem.configuracao.dto.ConfiguracaoRequest.Financeiro;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ConfiguracaoRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    private ConfiguracaoRequest valido() {
        return new ConfiguracaoRequest(
                new Concessionaria("Auto X", "12.345.678/0001-90", "(34) 3333-0000", "contato@x.com", "Uberlandia", "MG"),
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00"), null, null, null, null),
                new Financeiro(30, 30, null), null);
    }

    @Test
    void requestValido_semViolacoes() {
        assertThat(validator.validate(valido())).isEmpty();
    }

    @Test
    void nomeVazio_geraViolacao() {
        var req = new ConfiguracaoRequest(
                new Concessionaria("  ", null, null, null, null, null),
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00"), null, null, null, null),
                new Financeiro(30, 30, null), null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("concessionaria.nome"));
    }

    @Test
    void comissaoAcimaDe100_geraViolacao() {
        var req = new ConfiguracaoRequest(
                new Concessionaria("Auto X", null, null, null, null, null),
                new Comercial(new BigDecimal("150.00"), new BigDecimal("10.00"), null, null, null, null),
                new Financeiro(30, 30, null), null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("comercial.comissaoPadrao"));
    }

    @Test
    void diaDePagamentoForaDoIntervalo_geraViolacao() {
        var req = new ConfiguracaoRequest(
                new Concessionaria("Auto X", null, null, null, null, null),
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00"), null, null, null, null),
                new Financeiro(40, 30, null), null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("financeiro.diaPagamentoComissao"));
    }

    @Test
    void uf_comDuasLetras_ehValida() {
        assertThat(validator.validate(comUf("mg")))
                .noneMatch(v -> v.getPropertyPath().toString().equals("concessionaria.uf"));
    }

    @Test
    void uf_vazia_ehPermitida() {
        assertThat(validator.validate(comUf("")))
                .noneMatch(v -> v.getPropertyPath().toString().equals("concessionaria.uf"));
    }

    @Test
    void uf_comTresLetras_geraViolacao() {
        assertThat(validator.validate(comUf("ABC")))
                .anyMatch(v -> v.getPropertyPath().toString().equals("concessionaria.uf"));
    }

    @Test
    void uf_comDigito_geraViolacao() {
        assertThat(validator.validate(comUf("M1")))
                .anyMatch(v -> v.getPropertyPath().toString().equals("concessionaria.uf"));
    }

    @Test
    void prazoDaReserva_foraDe1a30_geraViolacao() {
        for (int dias : new int[] {0, 31}) {
            var req = new ConfiguracaoRequest(
                    new Concessionaria("Auto X", null, null, null, null, null),
                    new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00"), null, null, null, dias),
                    new Financeiro(30, 30, null), null);
            assertThat(validator.validate(req))
                    .anyMatch(v -> v.getPropertyPath().toString().equals("comercial.prazoReservaDias"));
        }
    }

    @Test
    void descontoDaPrimeiraParcela_acimaDe10_geraViolacaoNosDoisGrupos() {
        var req = new ConfiguracaoRequest(
                new Concessionaria("Auto X", null, null, null, null, null),
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00"), null, null, null, null),
                new Financeiro(30, 30, new BigDecimal("10.01")),
                new ConfiguracaoRequest.Consorcio(null, null, null, new BigDecimal("-1")));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("financeiro.descontoPrimeiraParcela"))
                .anyMatch(v -> v.getPropertyPath().toString().equals("consorcio.descontoPrimeiraParcela"));
    }

    private ConfiguracaoRequest comUf(String uf) {
        return new ConfiguracaoRequest(
                new Concessionaria("Auto X", null, null, null, null, uf),
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00"), null, null, null, null),
                new Financeiro(30, 30, null), null);
    }
}
