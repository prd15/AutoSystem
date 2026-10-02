package br.com.autosystem.financiamento.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

// Corpo de POST /api/financiamentos/simular (SimulacaoEntrada do front). Nada é gravado.
public record SimulacaoRequest(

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
        BigDecimal taxaMensal
) {
}
