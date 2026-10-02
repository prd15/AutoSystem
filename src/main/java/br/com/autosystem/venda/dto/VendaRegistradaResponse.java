package br.com.autosystem.venda.dto;

import br.com.autosystem.indicador.dto.IndicadoresResponse;

// Resposta 201 dos POST de venda (decisao do P.O. de 18/09/2026): a venda no formato do
// GET /api/vendas/{id} e os indicadores ja atualizados, no formato do GET /api/indicadores, para a
// tela atualizar os KPIs sem uma segunda chamada.
public record VendaRegistradaResponse(VendaDetalheResponse venda, IndicadoresResponse indicadores) {
}
