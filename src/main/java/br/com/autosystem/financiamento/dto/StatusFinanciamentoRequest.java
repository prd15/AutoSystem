package br.com.autosystem.financiamento.dto;

import br.com.autosystem.financiamento.StatusFinanciamento;
import jakarta.validation.constraints.NotNull;

// Corpo de PATCH /api/financiamentos/{id}/status.
public record StatusFinanciamentoRequest(

        @NotNull(message = "Informe a nova situação do contrato.")
        StatusFinanciamento status
) {
}
