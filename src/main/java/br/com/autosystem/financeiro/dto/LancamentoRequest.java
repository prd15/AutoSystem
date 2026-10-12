package br.com.autosystem.financeiro.dto;

import br.com.autosystem.commons.Formatos;
import br.com.autosystem.financeiro.CategoriaLancamento;
import br.com.autosystem.financeiro.FormaPagamento;
import br.com.autosystem.financeiro.StatusLancamento;
import br.com.autosystem.financeiro.TipoLancamento;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

// Corpo de POST/PUT /api/lancamentos (lancamento manual). venda_id e vendedor nunca vem do
// cliente (nulos no cadastro). Compatibilidade categoria x tipo e regra de "forma quando pago"
// sao checadas no service.
public record LancamentoRequest(

        @NotNull(message = "Informe o tipo do lançamento.")
        TipoLancamento tipo,

        @NotNull(message = "Informe a categoria do lançamento.")
        CategoriaLancamento categoria,

        @NotBlank(message = "Descreva o lançamento.")
        @Size(max = 200, message = "A descrição deve ter no máximo 200 caracteres")
        @Pattern(regexp = Formatos.COM_ALGUMA_LETRA, message = "A descrição deve ter pelo menos uma letra")
        String descricao,

        @NotNull(message = "Informe o valor.")
        @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero.")
        @Digits(integer = 10, fraction = 2, message = "O valor excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valor,

        @NotNull(message = "Informe a data.")
        LocalDate data,

        @NotNull(message = "Informe a situação do lançamento.")
        StatusLancamento status,

        // Obrigatória quando pago; ignorada (gravada nula) quando pendente — validado no service.
        FormaPagamento forma,

        Long veiculoId
) {
}
