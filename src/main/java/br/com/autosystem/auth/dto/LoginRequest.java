package br.com.autosystem.auth.dto;

import jakarta.validation.constraints.NotBlank;

// Corpo de POST /api/auth/login. E-mail e comparado sem diferenciar maiusculas e sem espacos.
public record LoginRequest(

        @NotBlank(message = "Informe o e-mail.")
        String email,

        @NotBlank(message = "Informe a senha.")
        String senha
) {
}
