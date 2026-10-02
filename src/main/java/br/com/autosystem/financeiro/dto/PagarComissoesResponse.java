package br.com.autosystem.financeiro.dto;

import java.math.BigDecimal;

// Total efetivamente quitado (0.00 quando o vendedor não tinha comissão pendente).
public record PagarComissoesResponse(BigDecimal totalPago) {
}
