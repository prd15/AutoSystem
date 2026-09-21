package br.com.autosystem.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Corpo de PUT /api/auth/senha: troca da propria senha. A conferencia da senha atual e a regra
// "nova != atual" ficam no service (dependem do hash gravado).
public record SenhaRequest(

        @NotBlank(message = "Informe a senha atual.")
        String senhaAtual,

        @NotBlank(message = "A nova senha deve ter pelo menos 6 caracteres.")
        @Size(min = 6, max = 72, message = "A nova senha deve ter pelo menos 6 caracteres.")
        String novaSenha
) {
}
