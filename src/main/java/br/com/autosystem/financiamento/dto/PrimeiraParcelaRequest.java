package br.com.autosystem.financiamento.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

// Corpo de POST /api/financiamentos/{id}/primeira-parcela: o dia em que o cliente pagou a 1a parcela ao banco.
public record PrimeiraParcelaRequest(

        @NotNull(message = "Informe a data do pagamento da 1ª parcela.")
        LocalDate dataPagamento
) {
}
