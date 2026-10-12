package br.com.autosystem.veiculo;

import br.com.autosystem.veiculo.dto.VeiculoRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class VeiculoRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    private VeiculoRequest base(Integer ano, BigDecimal preco, Integer km, String placa, String marca) {
        return new VeiculoRequest(marca, "Civic", ano, "Prata", km, preco, placa, null, null, null, null);
    }

    @Test
    void requestValido_semViolacoes() {
        var req = base(2021, new BigDecimal("100000.00"), 1000, "ABC1D23", "Honda");
        assertThat(validator.validate(req)).isEmpty();
    }

    @Test
    void placaVazia_ehPermitida() {
        var req = base(2021, new BigDecimal("100000.00"), 1000, "", "Honda");
        assertThat(validator.validate(req)).noneMatch(v -> v.getPropertyPath().toString().equals("placa"));
    }

    @Test
    void marcaVazia_geraViolacao() {
        var req = base(2021, new BigDecimal("100000.00"), 1000, "ABC1D23", "  ");
        assertThat(validator.validate(req)).anyMatch(v -> v.getPropertyPath().toString().equals("marca"));
    }

    // O intervalo do ano passou a ser validado no VeiculoService (chave de erro 'ano'),
    // entao esse caso e coberto por VeiculoServiceTest, nao pelo Bean Validation puro.

    @Test
    void precoZeroOuNegativo_geraViolacao() {
        var req = base(2021, new BigDecimal("0.00"), 1000, "ABC1D23", "Honda");
        assertThat(validator.validate(req)).anyMatch(v -> v.getPropertyPath().toString().equals("preco"));
    }

    @Test
    void quilometragemNegativa_geraViolacao() {
        var req = base(2021, new BigDecimal("100000.00"), -1, "ABC1D23", "Honda");
        assertThat(validator.validate(req)).anyMatch(v -> v.getPropertyPath().toString().equals("quilometragem"));
    }

    @Test
    void placaEmFormatoInvalido_geraViolacao() {
        var req = base(2021, new BigDecimal("100000.00"), 1000, "PLACA!!", "Honda");
        assertThat(validator.validate(req)).anyMatch(v -> v.getPropertyPath().toString().equals("placa"));
    }

    @Test
    void versaoAcimaDe50_geraViolacao() {
        var req = new VeiculoRequest("Honda", "Civic", 2021, "Prata", 1000,
                new BigDecimal("100000.00"), "ABC1D23", null, "x".repeat(51), null, null);
        assertThat(validator.validate(req)).anyMatch(v -> v.getPropertyPath().toString().equals("versao"));
    }

    @Test
    void precoComMaisDeDuasCasas_geraViolacao() {
        var req = base(2021, new BigDecimal("100000.999"), 1000, "ABC1D23", "Honda");
        assertThat(validator.validate(req)).anyMatch(v -> v.getPropertyPath().toString().equals("preco"));
    }

    // ---- validacoes de cadastro sugeridas pelo QA ----

    @Test
    void quilometragemAcimaDoTeto_geraViolacao() {
        var req = base(2021, new BigDecimal("100000.00"), 10_000_000, "ABC1D23", "Honda");
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("quilometragem")
                        && v.getMessage().equals("A quilometragem deve ser de no máximo 9.999.999 km"));
    }

    @Test
    void quilometragemNoTeto_ehValida() {
        var req = base(2021, new BigDecimal("100000.00"), 9_999_999, "ABC1D23", "Honda");
        assertThat(validator.validate(req)).isEmpty();
    }
}
