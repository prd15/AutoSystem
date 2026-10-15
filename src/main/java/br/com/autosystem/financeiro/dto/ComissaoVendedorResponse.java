package br.com.autosystem.financeiro.dto;

import java.math.BigDecimal;
import java.util.List;

// Comissões de um vendedor no período (store.comissoes), agrupadas pelo vendedor_id (null no grupo
// "—", das comissões sem vendedor). "vendas" é a quantidade de lançamentos de comissão;
// "faturamento" soma o valor_venda das vendas ligadas; "itens" vêm no formato do GET /api/lancamentos.
public record ComissaoVendedorResponse(
        Long vendedorId,
        String vendedor,
        long vendas,
        BigDecimal faturamento,
        BigDecimal gerada,
        BigDecimal paga,
        BigDecimal pendente,
        List<LancamentoResponse> itens
) {
}
