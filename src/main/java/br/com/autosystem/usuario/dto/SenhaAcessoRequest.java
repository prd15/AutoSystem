package br.com.autosystem.usuario.dto;

import br.com.autosystem.commons.validacao.SenhaBcrypt;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Corpo de PUT /api/funcionarios/{id}/acesso/senha: senha nova definida por admin/gerente para a
// conta de um funcionario (quem redefine nao precisa saber a senha atual).
public record SenhaAcessoRequest(

        @NotBlank(message = "A nova senha deve ter pelo menos 6 caracteres.")
        @Size(min = 6, message = "A nova senha deve ter pelo menos 6 caracteres.")
        @SenhaBcrypt
        String novaSenha
) {
}
