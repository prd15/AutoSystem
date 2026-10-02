package br.com.autosystem.financiamento.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

// Contrato criado junto com a venda (POST /api/vendas/com-financiamento, store
// registrarVendaComNovoFinanciamento). Cliente, veículo e vendedor vêm da venda; financiado, parcela
// e total são calculados no servidor. Mensagens do front.
public record FinanciamentoDaVendaRequest(

        @NotBlank(message = "Selecione o banco do financiamento.")
        @Size(max = 60, message = "O banco deve ter no máximo 60 caracteres")
        String banco,

        @NotNull(message = "Informe um valor de veículo válido.")
        @Digits(integer = 10, fraction = 2, message = "O valor do veículo excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valorVeiculo,

        @NotNull(message = "Informe a entrada.")
        @Digits(integer = 10, fraction = 2, message = "A entrada excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal entrada,

        @NotNull(message = "Selecione uma quantidade de parcelas válida.")
        Integer parcelas,

        @NotNull(message = "Informe a taxa mensal.")
        @Digits(integer = 1, fraction = 6, message = "A taxa mensal excede o formato permitido (fração mensal, ex.: 0.0189)")
        BigDecimal taxaMensal,

        @NotNull(message = "Informe a data da primeira parcela.")
        LocalDate inicio
) {
}
