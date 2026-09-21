package br.com.autosystem.funcionario;

import br.com.autosystem.funcionario.dto.FuncionarioRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// Validacao de formato do FuncionarioRequest (Bean Validation puro, sem subir contexto).
class FuncionarioRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    private FuncionarioRequest valido() {
        return new FuncionarioRequest("Patrícia Gomes", "123.456.789-10", "(34) 99999-1001",
                "patricia@x.com", Cargo.VENDEDOR, new BigDecimal("1.50"), StatusFuncionario.ATIVO,
                LocalDate.of(2025, 2, 10));
    }

    @Test
    void requestValido_semViolacoes() {
        assertThat(validator.validate(valido())).isEmpty();
    }

    @Test
    void nomeVazio_geraViolacao() {
        var req = new FuncionarioRequest("  ", "123.456.789-10", "(34) 99999-1001", null,
                Cargo.VENDEDOR, new BigDecimal("1.50"), null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("nome"));
    }

    @Test
    void cpfComMenosDe11Digitos_geraViolacao() {
        var req = new FuncionarioRequest("Ana", "1234567890", "(34) 99999-1001", null,
                Cargo.VENDEDOR, new BigDecimal("1.50"), null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("cpf"));
    }

    @Test
    void cpfComMascaraE11Digitos_ehValido() {
        assertThat(validator.validate(valido()))
                .noneMatch(v -> v.getPropertyPath().toString().equals("cpf"));
    }

    @Test
    void comissaoNegativa_geraViolacao() {
        var req = new FuncionarioRequest("Ana", "123.456.789-10", "(34) 99999-1001", null,
                Cargo.VENDEDOR, new BigDecimal("-1.00"), null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("comissao"));
    }

    @Test
    void cargoNulo_geraViolacao() {
        var req = new FuncionarioRequest("Ana", "123.456.789-10", "(34) 99999-1001", null,
                null, new BigDecimal("1.50"), null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("cargo"));
    }

    @Test
    void dataAdmissaoNula_geraViolacao() {
        var req = new FuncionarioRequest("Ana", "123.456.789-10", "(34) 99999-1001", null,
                Cargo.VENDEDOR, new BigDecimal("1.50"), null, null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("dataAdmissao"));
    }

    @Test
    void comissaoAusente_ehPermitida() {
        var req = new FuncionarioRequest("Ana", "123.456.789-10", "(34) 99999-1001", null,
                Cargo.FINANCEIRO, null, null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .noneMatch(v -> v.getPropertyPath().toString().equals("comissao"));
    }
}
