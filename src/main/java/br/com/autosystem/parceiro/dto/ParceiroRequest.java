package br.com.autosystem.parceiro.dto;

import br.com.autosystem.parceiro.TipoParceiro;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Corpo de POST/PUT /api/parceiros (so admin). cnpj opcional, com ou sem mascara; ativo ausente = true.
public record ParceiroRequest(

        @NotBlank(message = "Informe o nome do parceiro.")
        @Size(max = 80, message = "O nome deve ter no máximo 80 caracteres")
        String nome,

        @NotNull(message = "Informe o tipo do parceiro (banco ou administradora).")
        TipoParceiro tipo,

        @Size(max = 18, message = "O CNPJ deve ter no máximo 18 caracteres")
        String cnpj,

        Boolean ativo
) {
}
