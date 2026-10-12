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
        return new FuncionarioRequest("Patrícia Gomes", "123.456.789-09", "(34) 99999-1001",
                "patricia@x.com", Cargo.VENDEDOR, new BigDecimal("1.50"), StatusFuncionario.ATIVO,
                LocalDate.of(2025, 2, 10));
    }

    @Test
    void requestValido_semViolacoes() {
        assertThat(validator.validate(valido())).isEmpty();
    }

    @Test
    void nomeVazio_geraViolacao() {
        var req = new FuncionarioRequest("  ", "123.456.789-09", "(34) 99999-1001", null,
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
        var req = new FuncionarioRequest("Ana", "123.456.789-09", "(34) 99999-1001", null,
                Cargo.VENDEDOR, new BigDecimal("-1.00"), null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("comissao"));
    }

    @Test
    void cargoNulo_geraViolacao() {
        var req = new FuncionarioRequest("Ana", "123.456.789-09", "(34) 99999-1001", null,
                null, new BigDecimal("1.50"), null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("cargo"));
    }

    @Test
    void dataAdmissaoNula_geraViolacao() {
        var req = new FuncionarioRequest("Ana", "123.456.789-09", "(34) 99999-1001", null,
                Cargo.VENDEDOR, new BigDecimal("1.50"), null, null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("dataAdmissao"));
    }

    @Test
    void comissaoAusente_ehPermitida() {
        var req = new FuncionarioRequest("Ana", "123.456.789-09", "(34) 99999-1001", null,
                Cargo.FINANCEIRO, null, null, LocalDate.of(2025, 2, 10));
        assertThat(validator.validate(req))
                .noneMatch(v -> v.getPropertyPath().toString().equals("comissao"));
    }

    // ---- validacoes de cadastro sugeridas pelo QA ----

    private FuncionarioRequest com(String nome, String telefone, BigDecimal comissao, LocalDate admissao) {
        return new FuncionarioRequest(nome, "123.456.789-09", telefone, null,
                Cargo.VENDEDOR, comissao, null, admissao);
    }

    private boolean viola(FuncionarioRequest req, String campo, String mensagem) {
        return validator.validate(req).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals(campo) && v.getMessage().equals(mensagem));
    }

    @Test
    void nomeComNumeroOuSimbolo_geraViolacao() {
        for (String nome : new String[]{"Ana 2", "Vendedor_01", "Ana@Souza", "4na"}) {
            assertThat(viola(com(nome, "(34) 99999-1001", null, LocalDate.of(2025, 2, 10)),
                    "nome", "O nome não pode conter números nem símbolos")).as(nome).isTrue();
        }
    }

    @Test
    void nomeComAcentoApostrofoHifenEPonto_ehValido() {
        for (String nome : new String[]{"João D'Ávila", "Ana-Maria Conceição", "José Silva Jr."}) {
            assertThat(validator.validate(com(nome, "(34) 99999-1001", null, LocalDate.of(2025, 2, 10))))
                    .as(nome).isEmpty();
        }
    }

    // Nome vazio acusa so o "obrigatorio": o formato nao gera uma segunda mensagem para o mesmo campo.
    @Test
    void nomeVazio_acusaSoOObrigatorio() {
        assertThat(validator.validate(com("  ", "(34) 99999-1001", null, LocalDate.of(2025, 2, 10))))
                .filteredOn(v -> v.getPropertyPath().toString().equals("nome"))
                .extracting(v -> v.getMessage())
                .containsExactly("O nome é obrigatório");
    }

    @Test
    void telefoneSemDddOuIncompleto_geraViolacao() {
        for (String telefone : new String[]{"99999-1001", "123", "(34) 99999-10011"}) {
            assertThat(viola(com("Ana", telefone, null, LocalDate.of(2025, 2, 10)),
                    "telefone", "O telefone deve ter DDD e 10 ou 11 dígitos")).as(telefone).isTrue();
        }
    }

    @Test
    void telefoneFixoECelularComDdd_saoValidos() {
        for (String telefone : new String[]{"(34) 3222-1001", "(34) 99999-1001", "34999991001"}) {
            assertThat(validator.validate(com("Ana", telefone, null, LocalDate.of(2025, 2, 10))))
                    .as(telefone).isEmpty();
        }
    }

    @Test
    void telefoneVazio_acusaSoOObrigatorio() {
        assertThat(validator.validate(com("Ana", " ", null, LocalDate.of(2025, 2, 10))))
                .filteredOn(v -> v.getPropertyPath().toString().equals("telefone"))
                .extracting(v -> v.getMessage())
                .containsExactly("O telefone é obrigatório");
    }

    @Test
    void comissaoAcimaDe100_geraViolacao() {
        assertThat(viola(com("Ana", "(34) 99999-1001", new BigDecimal("100.01"), LocalDate.of(2025, 2, 10)),
                "comissao", "A comissão não pode passar de 100%")).isTrue();
        assertThat(viola(com("Ana", "(34) 99999-1001", new BigDecimal("500"), LocalDate.of(2025, 2, 10)),
                "comissao", "A comissão não pode passar de 100%")).isTrue();
    }

    @Test
    void comissaoDe100_ehValida() {
        assertThat(validator.validate(com("Ana", "(34) 99999-1001", new BigDecimal("100.00"), LocalDate.of(2025, 2, 10))))
                .isEmpty();
    }

    // Dois dias a frente: "futura" de qualquer fuso em que o teste rode.
    @Test
    void dataDeAdmissaoFutura_geraViolacao() {
        assertThat(viola(com("Ana", "(34) 99999-1001", null, LocalDate.now().plusDays(2)),
                "dataAdmissao", "A data de admissão não pode ser futura")).isTrue();
    }

    @Test
    void dataDeAdmissaoPassada_ehValida() {
        assertThat(validator.validate(com("Ana", "(34) 99999-1001", null, LocalDate.now().minusDays(2))))
                .isEmpty();
    }
}
