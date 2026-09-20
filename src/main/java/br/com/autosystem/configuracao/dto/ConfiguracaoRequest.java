package br.com.autosystem.configuracao.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// Entrada do PUT /api/configuracoes. Mesma estrutura aninhada da resposta.
public record ConfiguracaoRequest(

        @NotNull(message = "Os dados da concessionaria sao obrigatorios")
        @Valid Concessionaria concessionaria,

        @NotNull(message = "Os parametros comerciais sao obrigatorios")
        @Valid Comercial comercial,

        @NotNull(message = "Os parametros financeiros sao obrigatorios")
        @Valid Financeiro financeiro
) {

    public record Concessionaria(
            @NotBlank(message = "Informe o nome da concessionária")
            @Size(max = 120, message = "O nome deve ter no máximo 120 caracteres")
            String nome,

            @Size(max = 18, message = "O CNPJ deve ter no máximo 18 caracteres")
            String cnpj,

            @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres")
            String telefone,

            @Email(message = "E-mail em formato inválido")
            @Size(max = 100, message = "O e-mail deve ter no máximo 100 caracteres")
            String email,

            @Size(max = 80, message = "A cidade deve ter no máximo 80 caracteres")
            String cidade,

            // Opcional; se informada, exatamente 2 letras (aceita vazio para "sem UF").
            @Pattern(regexp = "^$|^[A-Za-z]{2}$", message = "A UF deve ter exatamente 2 letras")
            String uf
    ) {
    }

    public record Comercial(
            @NotNull(message = "Informe a comissão padrão")
            @DecimalMin(value = "0.00", message = "A comissão padrão não pode ser negativa")
            @DecimalMax(value = "100.00", message = "A comissão padrão não pode passar de 100%")
            @Digits(integer = 3, fraction = 2, message = "Comissão padrão inválida")
            BigDecimal comissaoPadrao,

            @NotNull(message = "Informe o limite de desconto")
            @DecimalMin(value = "0.00", message = "O limite de desconto não pode ser negativo")
            @DecimalMax(value = "100.00", message = "O limite de desconto não pode passar de 100%")
            @Digits(integer = 3, fraction = 2, message = "Limite de desconto inválido")
            BigDecimal limiteDesconto
    ) {
    }

    public record Financeiro(
            @NotNull(message = "Informe o dia de pagamento da comissão")
            @Min(value = 1, message = "O dia de pagamento deve estar entre 1 e 31")
            @Max(value = 31, message = "O dia de pagamento deve estar entre 1 e 31")
            Integer diaPagamentoComissao,

            @NotNull(message = "Informe o prazo da primeira parcela")
            @Min(value = 0, message = "O prazo da primeira parcela não pode ser negativo")
            @Max(value = 365, message = "O prazo da primeira parcela deve ser no máximo 365 dias")
            Integer prazoPrimeiraParcela
    ) {
    }
}
