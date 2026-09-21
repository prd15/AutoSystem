package br.com.autosystem.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Corpo de PUT /api/auth/conta: o usuario logado edita o proprio nome e e-mail.
public record ContaRequest(

        @NotBlank(message = "Informe o nome do usuário.")
        @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres")
        String nome,

        @NotBlank(message = "Informe o e-mail do usuário.")
        @Email(message = "E-mail em formato inválido")
        @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres")
        String email
) {
}
