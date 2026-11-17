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
        @Valid Financeiro financeiro,

        // Opcional: ausente, os lances ficam como estao (clientes anteriores a V13 nao enviam o bloco).
        @Valid Consorcio consorcio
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
            @DecimalMax(value = "10.00", message = "O limite de desconto não pode passar de 10%")
            @Digits(integer = 3, fraction = 2, message = "Limite de desconto inválido")
            BigDecimal limiteDesconto,

            // Os quatro abaixo sao opcionais: ausentes, mantem o valor atual.
            @DecimalMin(value = "0.00", message = "O teto de comissão não pode ser negativo")
            @DecimalMax(value = "100.00", message = "O teto de comissão não pode passar de 100%")
            @Digits(integer = 3, fraction = 2, message = "Teto de comissão inválido")
            BigDecimal comissaoMaxima,

            @Min(value = 0, message = "O prazo para vendas retroativas não pode ser negativo")
            @Max(value = 365, message = "O prazo para vendas retroativas deve ser no máximo 365 dias")
            Integer vendaDiasRetroativos,

            @DecimalMin(value = "0.00", message = "O acréscimo máximo da venda não pode ser negativo")
            @DecimalMax(value = "100.00", message = "O acréscimo máximo da venda não pode passar de 100%")
            @Digits(integer = 3, fraction = 2, message = "Acréscimo máximo da venda inválido")
            BigDecimal vendaAcrescimoMaximo,

            // Opcional como os de cima (anterior a V17): ausente, mantem o prazo atual.
            @Min(value = 1, message = "O prazo da reserva deve ser de pelo menos 1 dia")
            @Max(value = 30, message = "O prazo da reserva deve ser de no máximo 30 dias")
            Integer prazoReservaDias
    ) {
    }

    public record Financeiro(
            @NotNull(message = "Informe o dia de pagamento da comissão")
            @Min(value = 1, message = "O dia de pagamento deve estar entre 1 e 31")
            @Max(value = 31, message = "O dia de pagamento deve estar entre 1 e 31")
            Integer diaPagamentoComissao,

            @NotNull(message = "Informe o prazo da primeira parcela")
            @Min(value = 1, message = "O prazo da primeira parcela deve ser de pelo menos 1 dia")
            @Max(value = 365, message = "O prazo da primeira parcela deve ser no máximo 365 dias")
            Integer prazoPrimeiraParcela,

            // Opcional (anterior a V18): ausente, mantem. De 0 a 10%.
            @DecimalMin(value = "0.00", message = "O desconto da 1ª parcela do financiamento deve ficar entre 0% e 10%")
            @DecimalMax(value = "10.00", message = "O desconto da 1ª parcela do financiamento deve ficar entre 0% e 10%")
            @Digits(integer = 3, fraction = 2, message = "Desconto da 1ª parcela do financiamento inválido")
            BigDecimal descontoPrimeiraParcela
    ) {
    }

    // Todos opcionais: ausente = mantem. A coerencia entre eles (minimo <= maximo) e conferida no service.
    public record Consorcio(
            @DecimalMin(value = "0.01", message = "O lance fixo mínimo deve ser maior que zero")
            @DecimalMax(value = "100.00", message = "O lance fixo mínimo não pode passar de 100%")
            @Digits(integer = 3, fraction = 2, message = "Lance fixo mínimo inválido")
            BigDecimal lanceFixoMinimo,

            @DecimalMin(value = "0.01", message = "O lance fixo máximo deve ser maior que zero")
            @DecimalMax(value = "100.00", message = "O lance fixo máximo não pode passar de 100%")
            @Digits(integer = 3, fraction = 2, message = "Lance fixo máximo inválido")
            BigDecimal lanceFixoMaximo,

            @DecimalMin(value = "0.01", message = "O teto do lance embutido deve ser maior que zero")
            @DecimalMax(value = "100.00", message = "O teto do lance embutido não pode passar de 100%")
            @Digits(integer = 3, fraction = 2, message = "Teto do lance embutido inválido")
            BigDecimal lanceEmbutidoMaximo,

            @DecimalMin(value = "0.00", message = "O desconto da 1ª parcela do consórcio deve ficar entre 0% e 10%")
            @DecimalMax(value = "10.00", message = "O desconto da 1ª parcela do consórcio deve ficar entre 0% e 10%")
            @Digits(integer = 3, fraction = 2, message = "Desconto da 1ª parcela do consórcio inválido")
            BigDecimal descontoPrimeiraParcela
    ) {
    }
}
