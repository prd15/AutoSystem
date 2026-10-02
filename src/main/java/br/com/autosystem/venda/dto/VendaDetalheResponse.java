package br.com.autosystem.venda.dto;

import br.com.autosystem.consorcio.dto.ConsorcioResponse;
import br.com.autosystem.financiamento.dto.FinanciamentoResponse;
import br.com.autosystem.venda.Venda;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

// Detalhe da venda (GET /api/vendas/{id} e a "venda" da resposta do POST): os campos do item da
// listagem (desembrulhados, no mesmo nivel) e mais o contrato de financiamento e a cota de consorcio
// usados, no formato de GET /api/financiamentos e GET /api/consorcios (null quando a forma nao os
// usa), que o venda-detalhes-sheet exibe sem segunda chamada.
public record VendaDetalheResponse(
        @JsonUnwrapped VendaResponse resumo,
        FinanciamentoResponse financiamento,
        ConsorcioResponse consorcio
) {

    public static VendaDetalheResponse from(Venda v) {
        return new VendaDetalheResponse(
                VendaResponse.from(v),
                v.getFinanciamento() == null ? null : FinanciamentoResponse.from(v.getFinanciamento()),
                v.getConsorcio() == null ? null : ConsorcioResponse.from(v.getConsorcio()));
    }
}
