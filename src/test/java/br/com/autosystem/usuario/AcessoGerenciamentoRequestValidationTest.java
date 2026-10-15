package br.com.autosystem.usuario;

import br.com.autosystem.usuario.dto.AcessoAtualizacaoRequest;
import br.com.autosystem.usuario.dto.SenhaAcessoRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AcessoGerenciamentoRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void atualizacaoValida_semViolacoes() {
        assertThat(validator.validate(new AcessoAtualizacaoRequest("ana@autosystem.com.br", Perfil.GERENTE, false)))
                .isEmpty();
    }

    @Test
    void atualizacao_emailVazio_geraViolacao() {
        assertThat(validator.validate(new AcessoAtualizacaoRequest(" ", Perfil.VENDEDOR, true)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("email")
                        && v.getMessage().equals("Informe o e-mail de acesso."));
    }

    @Test
    void atualizacao_emailMalFormado_geraViolacao() {
        assertThat(validator.validate(new AcessoAtualizacaoRequest("ana-sem-arroba", Perfil.VENDEDOR, true)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("email")
                        && v.getMessage().equals("E-mail em formato inválido"));
    }

    @Test
    void atualizacao_emailComMaisDe150_geraViolacao() {
        String email = "a".repeat(145) + "@x.com";
        assertThat(validator.validate(new AcessoAtualizacaoRequest(email, Perfil.VENDEDOR, true)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("email")
                        && v.getMessage().equals("O e-mail deve ter no máximo 150 caracteres"));
    }

    @Test
    void atualizacao_perfilNulo_geraViolacao() {
        assertThat(validator.validate(new AcessoAtualizacaoRequest("ana@x.com", null, true)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("perfil")
                        && v.getMessage().equals("Informe o perfil de acesso."));
    }

    @Test
    void atualizacao_ativoNulo_geraViolacao() {
        assertThat(validator.validate(new AcessoAtualizacaoRequest("ana@x.com", Perfil.VENDEDOR, null)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("ativo")
                        && v.getMessage().equals("Informe se o acesso está ativo."));
    }

    @Test
    void senhaValida_semViolacoes() {
        assertThat(validator.validate(new SenhaAcessoRequest("123456"))).isEmpty();
        assertThat(validator.validate(new SenhaAcessoRequest("a".repeat(72)))).isEmpty();
    }

    @Test
    void senha_curtaOuVazia_geraViolacao() {
        for (String senha : new String[]{"12345", "", "   "}) {
            assertThat(validator.validate(new SenhaAcessoRequest(senha)))
                    .as("senha '%s'", senha)
                    .anyMatch(v -> v.getPropertyPath().toString().equals("novaSenha")
                            && v.getMessage().equals("A nova senha deve ter pelo menos 6 caracteres."));
        }
    }

    // O teto e o do BCrypt, em bytes: 73 letras simples, ou 40 "ç" (80 bytes), passam do limite.
    @Test
    void senha_acimaDe72Bytes_geraViolacaoComOMotivo() {
        for (String senha : new String[]{"a".repeat(73), "ç".repeat(40)}) {
            assertThat(validator.validate(new SenhaAcessoRequest(senha)))
                    .as("senha com %d caracteres", senha.length())
                    .anyMatch(v -> v.getPropertyPath().toString().equals("novaSenha")
                            && v.getMessage().equals(
                            "A senha deve ter no máximo 72 caracteres (letras com acento contam como dois)."));
        }
    }

    @Test
    void senha_de72BytesComAcento_ehValida() {
        assertThat(validator.validate(new SenhaAcessoRequest("ç".repeat(36)))).isEmpty();
    }

    @Test
    void senha_nula_geraViolacao() {
        assertThat(validator.validate(new SenhaAcessoRequest(null)))
                .anyMatch(v -> v.getPropertyPath().toString().equals("novaSenha"));
    }
}
