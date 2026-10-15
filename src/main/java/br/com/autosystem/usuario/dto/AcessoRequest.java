package br.com.autosystem.usuario.dto;

import br.com.autosystem.usuario.Perfil;
import jakarta.validation.constraints.Email;
import br.com.autosystem.commons.validacao.SenhaBcrypt;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Corpo de POST /api/funcionarios/{id}/acesso: cria a conta de login do funcionario.
// perfil e ativo sao opcionais (padrao VENDEDOR e ativo). A senha inicial vira hash BCrypt.
public record AcessoRequest(

        @NotBlank(message = "Informe o e-mail de acesso.")
        @Email(message = "E-mail em formato inválido")
        @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres")
        String email,

        @NotBlank(message = "A senha inicial deve ter pelo menos 6 caracteres.")
        @Size(min = 6, message = "A senha inicial deve ter pelo menos 6 caracteres.")
        @SenhaBcrypt
        String senha,

        Perfil perfil,

        Boolean ativo
) {
}
