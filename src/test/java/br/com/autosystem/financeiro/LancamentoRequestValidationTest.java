package br.com.autosystem.financeiro;

import br.com.autosystem.financeiro.dto.LancamentoRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// Validacao de formato do LancamentoRequest (Bean Validation puro).
class LancamentoRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    private LancamentoRequest valido() {
        return new LancamentoRequest(TipoLancamento.SAIDA, CategoriaLancamento.MARKETING, "Anúncios",
                new BigDecimal("1200.00"), LocalDate.of(2026, 9, 10), StatusLancamento.PENDENTE, null, null);
    }

    @Test
    void requestValido_semViolacoes() {
        assertThat(validator.validate(valido())).isEmpty();
    }

    @Test
    void descricaoVazia_geraViolacao() {
        var req = new LancamentoRequest(TipoLancamento.SAIDA, CategoriaLancamento.MARKETING, "  ",
                new BigDecimal("10.00"), LocalDate.of(2026, 9, 10), StatusLancamento.PENDENTE, null, null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("descricao")
                        && v.getMessage().equals("Descreva o lançamento."));
    }

    @Test
    void valorNulo_geraViolacao() {
        var req = new LancamentoRequest(TipoLancamento.SAIDA, CategoriaLancamento.MARKETING, "Anúncios",
                null, LocalDate.of(2026, 9, 10), StatusLancamento.PENDENTE, null, null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("valor")
                        && v.getMessage().equals("Informe o valor."));
    }

    @Test
    void valorZeroOuNegativo_geraViolacao() {
        var req = new LancamentoRequest(TipoLancamento.SAIDA, CategoriaLancamento.MARKETING, "Anúncios",
                new BigDecimal("0.00"), LocalDate.of(2026, 9, 10), StatusLancamento.PENDENTE, null, null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("valor")
                        && v.getMessage().equals("O valor deve ser maior que zero."));
    }

    @Test
    void dataNula_geraViolacao() {
        var req = new LancamentoRequest(TipoLancamento.SAIDA, CategoriaLancamento.MARKETING, "Anúncios",
                new BigDecimal("10.00"), null, StatusLancamento.PENDENTE, null, null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("data")
                        && v.getMessage().equals("Informe a data."));
    }

    @Test
    void tipoECategoriaNulos_geramViolacao() {
        var req = new LancamentoRequest(null, null, "Anúncios",
                new BigDecimal("10.00"), LocalDate.of(2026, 9, 10), StatusLancamento.PENDENTE, null, null);
        assertThat(validator.validate(req))
                .anyMatch(v -> v.getPropertyPath().toString().equals("tipo"))
                .anyMatch(v -> v.getPropertyPath().toString().equals("categoria"));
    }

    private LancamentoRequest comDescricao(String descricao) {
        return new LancamentoRequest(TipoLancamento.SAIDA, CategoriaLancamento.MARKETING, descricao,
                new BigDecimal("10.00"), LocalDate.of(2026, 9, 10), StatusLancamento.PENDENTE, null, null);
    }

    @Test
    void descricaoSoComNumerosOuSimbolos_geraViolacao() {
        assertThat(validator.validate(comDescricao("12345")))
                .anyMatch(v -> v.getPropertyPath().toString().equals("descricao")
                        && v.getMessage().equals("A descrição deve ter pelo menos uma letra"));
        assertThat(validator.validate(comDescricao("---")))
                .anyMatch(v -> v.getPropertyPath().toString().equals("descricao"));
    }

    @Test
    void descricaoComLetraENumeros_passa() {
        assertThat(validator.validate(comDescricao("Parcela 3 da loja"))).isEmpty();
        assertThat(validator.validate(comDescricao("IPVA 2026"))).isEmpty();
    }

    @Test
    void descricaoVazia_geraSoAMensagemDeObrigatorio() {
        assertThat(validator.validate(comDescricao("  ")))
                .filteredOn(v -> v.getPropertyPath().toString().equals("descricao"))
                .hasSize(1);
    }
}
