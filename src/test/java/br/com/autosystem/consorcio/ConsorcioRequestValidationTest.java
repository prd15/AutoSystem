package br.com.autosystem.consorcio;

import br.com.autosystem.consorcio.dto.ConsorcioRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// Formato do corpo da cota (Bean Validation puro), com as mensagens de consorcio-sheet.tsx.
class ConsorcioRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void corpoValido_semViolacoes() {
        var req = new ConsorcioRequest(1L, "Beatriz Ramos", "AutoSystem Consórcios", "GRP-2026-02",
                new BigDecimal("120000.00"), 80, LocalDate.of(2026, 9, 5), StatusConsorcio.ATIVO,
                TipoLance.SEM_LANCE, null, null, null);
        assertThat(validator.validate(req)).isEmpty();
    }

    @Test
    void camposObrigatorios_usamAsMensagensDaTela() {
        var req = new ConsorcioRequest(null, null, " ", "", new BigDecimal("0.00"), null, null, null, null, null, null, null);

        assertThat(validator.validate(req))
                .extracting(v -> v.getPropertyPath() + ": " + v.getMessage())
                .contains(
                        "clienteId: Selecione um cliente.",
                        "administradora: Informe a administradora.",
                        "grupo: Selecione um grupo de consórcio.",
                        "valorCarta: Informe o valor da carta.",
                        "parcelas: Informe a quantidade de parcelas.",
                        "dataAdesao: Informe a data de adesão.");
    }
}
