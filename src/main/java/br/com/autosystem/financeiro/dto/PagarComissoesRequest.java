package br.com.autosystem.financeiro.dto;

import br.com.autosystem.financeiro.FormaPagamento;
import jakarta.validation.constraints.NotNull;

// Corpo de POST /api/comissoes/pagar: quita todas as comissões pendentes do vendedor. vendedor_id
// identifica a pessoa; o nome continua aceito quando é de um vendedor só (quem manda só o nome de
// homônimos recebe 422 pedindo o vendedor_id). Um dos dois é obrigatório (conferido no service).
public record PagarComissoesRequest(

        String vendedor,

        @NotNull(message = "Informe como foi pago.")
        FormaPagamento forma,

        Long vendedorId
) {
}
