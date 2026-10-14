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
        assertThat(validator.validate(new PagarComissoesRequest("Alan Ferreira", FormaPagamento.PIX, null))).isEmpty();
    }

    // Vendedor (nome) ou vendedor_id: um dos dois e cobrado no service, com 422 no campo vendedor.
    @Test
    void semVendedorNoCorpo_naoViolaNaValidacaoDoCorpo() {
        assertThat(validator.validate(new PagarComissoesRequest(null, FormaPagamento.PIX, null))).isEmpty();
        assertThat(validator.validate(new PagarComissoesRequest(null, FormaPagamento.PIX, 7L))).isEmpty();
    }

    @Test
    void formaNula_geraViolacao() {
        assertThat(validator.validate(new PagarComissoesRequest("Alan Ferreira", null, null)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("forma")
                        && v.getMessage().equals("Informe como foi pago."));
    }
}
