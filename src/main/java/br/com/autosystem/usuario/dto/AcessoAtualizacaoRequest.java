package br.com.autosystem.usuario.dto;

import br.com.autosystem.usuario.Perfil;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Corpo de PUT /api/funcionarios/{id}/acesso: edita a conta de login que o funcionario ja tem.
// Os tres campos sao obrigatorios (o PUT substitui tudo o que e editavel); a senha tem rota propria.
public record AcessoAtualizacaoRequest(

        @NotBlank(message = "Informe o e-mail de acesso.")
        @Email(message = "E-mail em formato inválido")
        @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres")
        String email,

        @NotNull(message = "Informe o perfil de acesso.")
        Perfil perfil,

        @NotNull(message = "Informe se o acesso está ativo.")
        Boolean ativo
) {
}
