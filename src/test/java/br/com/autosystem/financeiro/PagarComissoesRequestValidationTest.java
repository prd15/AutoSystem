package br.com.autosystem.financeiro;

import br.com.autosystem.financeiro.dto.PagarComissoesRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PagarComissoesRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void requestValido_semViolacoes() {
        assertThat(validator.validate(new PagarComissoesRequest("Alan Ferreira", FormaPagamento.PIX))).isEmpty();
    }

    @Test
    void vendedorVazio_geraViolacao() {
        assertThat(validator.validate(new PagarComissoesRequest("  ", FormaPagamento.PIX)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("vendedor")
                        && v.getMessage().equals("Informe o vendedor."));
    }

    @Test
    void formaNula_geraViolacao() {
        assertThat(validator.validate(new PagarComissoesRequest("Alan Ferreira", null)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("forma")
                        && v.getMessage().equals("Informe como foi pago."));
    }
}
