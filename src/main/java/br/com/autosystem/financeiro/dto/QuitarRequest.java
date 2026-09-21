package br.com.autosystem.financeiro.dto;

import br.com.autosystem.financeiro.FormaPagamento;
import jakarta.validation.constraints.NotNull;

// Corpo de PATCH /api/lancamentos/{id}/quitar.
public record QuitarRequest(

        @NotNull(message = "Informe como foi pago.")
        FormaPagamento forma
) {
}
