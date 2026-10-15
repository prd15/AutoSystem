package br.com.autosystem.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Corpo de POST /api/auth/login. E-mail e comparado sem diferenciar maiusculas e sem espacos.
public record LoginRequest(

        @NotBlank(message = "Informe o e-mail.")
        @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres")
        String email,

        // Folga sobre os 72 bytes do BCrypt: so barra corpo absurdo antes de chegar ao hash.
        @NotBlank(message = "Informe a senha.")
        @Size(max = 200, message = "A senha deve ter no máximo 200 caracteres")
        String senha
) {
}
