package br.com.autosystem.financeiro.dto;

import br.com.autosystem.financeiro.FormaPagamento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

// Corpo de POST /api/comissoes/pagar: quita todas as comissões pendentes do vendedor.
public record PagarComissoesRequest(

        @NotBlank(message = "Informe o vendedor.")
        String vendedor,

        @NotNull(message = "Informe como foi pago.")
        FormaPagamento forma
) {
}
