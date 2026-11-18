package br.com.autosystem.financiamento;

import br.com.autosystem.financiamento.dto.FinanciamentoRequest;
import br.com.autosystem.financiamento.dto.SimulacaoRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// Formato dos corpos de cadastro e simulação (Bean Validation puro). As regras entre campos
// (entrada < valor, parcelas válidas...) ficam no service e são cobertas no contrato.
class FinanciamentoRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private FinanciamentoRequest valido() {
        return new FinanciamentoRequest(1L, 2L, "Alan Ferreira", 7L, new BigDecimal("109500.00"),
                new BigDecimal("25000.00"), new BigDecimal("84500.00"), 48, new BigDecimal("0.0189"),
                LocalDate.of(2026, 10, 5), StatusFinanciamento.AGUARDANDO_PRIMEIRA_PARCELA, null);
    }

    @Test
    void cadastroValido_semViolacoes() {
        assertThat(validator.validate(valido())).isEmpty();
    }

    @Test
    void cadastroSemClienteVeiculoBancoEInicio_apontaCadaCampo() {
        var req = new FinanciamentoRequest(null, null, null, null, new BigDecimal("109500.00"),
                new BigDecimal("25000.00"), new BigDecimal("84500.00"), 48, new BigDecimal("0.0189"), null, null, null);

        assertThat(validator.validate(req))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("clienteId", "veiculoId", "bancoId", "inicio");
    }

    @Test
    void taxaComMaisDeSeisCasas_geraViolacao() {
        var req = new FinanciamentoRequest(1L, 2L, null, 7L, new BigDecimal("109500.00"),
                new BigDecimal("25000.00"), new BigDecimal("84500.00"), 48, new BigDecimal("0.0189001"),
                LocalDate.of(2026, 10, 5), null, null);

        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("taxaMensal"));
    }

    @Test
    void simulacaoSemParcelas_geraViolacaoComAMensagemDoFront() {
        var req = new SimulacaoRequest(new BigDecimal("109500.00"), new BigDecimal("25000.00"), null,
                new BigDecimal("0.0189"));

        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("parcelas")
                        && v.getMessage().equals("Selecione uma quantidade de parcelas válida."));
    }
}
