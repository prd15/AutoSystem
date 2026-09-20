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
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00")),
                new Financeiro(30, 30));
    }

    @Test
    void requestValido_semViolacoes() {
        assertThat(validator.validate(valido())).isEmpty();
    }

    @Test
    void nomeVazio_geraViolacao() {
        var req = new ConfiguracaoRequest(
                new Concessionaria("  ", null, null, null, null, null),
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00")),
                new Financeiro(30, 30));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("concessionaria.nome"));
    }

    @Test
    void comissaoAcimaDe100_geraViolacao() {
        var req = new ConfiguracaoRequest(
                new Concessionaria("Auto X", null, null, null, null, null),
                new Comercial(new BigDecimal("150.00"), new BigDecimal("10.00")),
                new Financeiro(30, 30));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("comercial.comissaoPadrao"));
    }

    @Test
    void diaDePagamentoForaDoIntervalo_geraViolacao() {
        var req = new ConfiguracaoRequest(
                new Concessionaria("Auto X", null, null, null, null, null),
                new Comercial(new BigDecimal("1.50"), new BigDecimal("10.00")),
                new Financeiro(40, 30));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("financeiro.diaPagamentoComissao"));
    }
}
