package br.com.autosystem.consorcio.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

// Corpo de POST /api/consorcios/{id}/primeira-parcela: o dia em que o cliente pagou a 1a parcela a administradora.
public record PrimeiraParcelaDaCotaRequest(

        @NotNull(message = "Informe a data do pagamento da 1ª parcela.")
        LocalDate dataPagamento
) {
}
