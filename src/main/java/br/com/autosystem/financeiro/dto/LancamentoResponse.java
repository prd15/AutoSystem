package br.com.autosystem.financeiro.dto;

import br.com.autosystem.financeiro.CategoriaLancamento;
import br.com.autosystem.financeiro.FormaPagamento;
import br.com.autosystem.financeiro.Lancamento;
import br.com.autosystem.financeiro.StatusLancamento;
import br.com.autosystem.financeiro.TipoLancamento;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saida em snake_case. "data" e derivada (pago_em quando pago, senao vencimento). "vendedor" e o
// nome do funcionario vinculado (comissao gerada por venda) ou null (lancamento manual).
public record LancamentoResponse(
        Long id,
        TipoLancamento tipo,
        CategoriaLancamento categoria,
        String descricao,
        BigDecimal valor,
        LocalDate data,
        StatusLancamento status,
        FormaPagamento forma,
        Long vendaId,
        Long veiculoId,
        String vendedor
) {
    public static LancamentoResponse from(Lancamento l, String vendedor) {
        return new LancamentoResponse(
                l.getId(), l.getTipo(), l.getCategoria(), l.getDescricao(), l.getValor(),
                l.getData(), l.getStatus(), l.getForma(), l.getVendaId(), l.getVeiculoId(), vendedor);
    }
}
