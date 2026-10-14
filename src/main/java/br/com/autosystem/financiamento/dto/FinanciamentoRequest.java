package br.com.autosystem.financiamento.dto;

import br.com.autosystem.financiamento.StatusFinanciamento;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

// Corpo de POST /api/financiamentos. Parcela e total NAO vêm do cliente: o servidor calcula.
// vendedor: nome (admin/gerente escolhem; vendedor logado sempre registra em nome próprio) ou nulo.
// status: situação inicial (em_analise | aprovado | ativo); ausente = em_analise.
// Regras de negócio entre campos (entrada < valor, financiado = valor − entrada, parcelas
// válidas, taxa ≥ 0) são checadas no service, com as mensagens do front.
public record FinanciamentoRequest(

        @NotNull(message = "Selecione um cliente.")
        Long clienteId,

        @NotNull(message = "Selecione um veículo.")
        Long veiculoId,

        String vendedor,

        @NotBlank(message = "Informe o banco.")
        @Size(max = 60, message = "O banco deve ter no máximo 60 caracteres")
        String banco,

        @NotNull(message = "Informe um valor de veículo válido.")
        @Digits(integer = 10, fraction = 2, message = "O valor do veículo excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valorVeiculo,

        @NotNull(message = "Informe a entrada.")
        @Digits(integer = 10, fraction = 2, message = "A entrada excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal entrada,

        @NotNull(message = "O valor financiado deve ser maior que zero.")
        @Digits(integer = 10, fraction = 2, message = "O valor financiado excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valorFinanciado,

        @NotNull(message = "Selecione uma quantidade de parcelas válida.")
        Integer parcelas,

        @NotNull(message = "Informe a taxa mensal.")
        @Digits(integer = 1, fraction = 6, message = "A taxa mensal excede o formato permitido (fração mensal, ex.: 0.0189)")
        BigDecimal taxaMensal,

        @NotNull(message = "Informe a data da primeira parcela.")
        LocalDate inicio,

        StatusFinanciamento status,

        // Identifica o vendedor (admin/gerente), inclusive entre homonimos; tem prioridade sobre o nome.
        Long vendedorId
) {
}
