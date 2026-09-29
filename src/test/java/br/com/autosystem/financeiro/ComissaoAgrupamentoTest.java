package br.com.autosystem.financeiro;

import br.com.autosystem.financeiro.dto.ComissaoVendedorResponse;
import br.com.autosystem.financeiro.dto.LancamentoResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Regra de agrupamento das comissões (função pura, sem banco): mesma conta do store.comissoes.
class ComissaoAgrupamentoTest {

    private LancamentoResponse comissao(long id, String vendedor, String valor, StatusLancamento status, Long vendaId) {
        return new LancamentoResponse(id, TipoLancamento.SAIDA, CategoriaLancamento.COMISSAO, "Comissão",
                new BigDecimal(valor), LocalDate.of(2026, 9, 30), status,
                status == StatusLancamento.PAGO ? FormaPagamento.PIX : null, vendaId, null, vendedor);
    }

    @Test
    void agrupaPorVendedor_somandoGeradaPagaPendenteEFaturamento() {
        List<LancamentoResponse> itens = List.of(
                comissao(1, "Alan Ferreira", "1800.00", StatusLancamento.PENDENTE, 10L),
                comissao(2, "Alan Ferreira", "900.00", StatusLancamento.PAGO, 11L));
        Map<Long, BigDecimal> valorVenda = Map.of(10L, new BigDecimal("100000.00"), 11L, new BigDecimal("50000.00"));

        List<ComissaoVendedorResponse> grupos = ComissaoService.agrupar(itens, valorVenda);

        assertThat(grupos).hasSize(1);
        ComissaoVendedorResponse alan = grupos.get(0);
        assertThat(alan.vendedor()).isEqualTo("Alan Ferreira");
        assertThat(alan.vendas()).isEqualTo(2);
        assertThat(alan.faturamento()).isEqualByComparingTo("150000.00");
        assertThat(alan.gerada()).isEqualByComparingTo("2700.00");
        assertThat(alan.paga()).isEqualByComparingTo("900.00");
        assertThat(alan.pendente()).isEqualByComparingTo("1800.00");
        assertThat(alan.itens()).extracting(LancamentoResponse::id).containsExactly(1L, 2L); // ordem da listagem
    }

    @Test
    void ordenaPorComissaoGeradaDesc() {
        List<LancamentoResponse> itens = List.of(
                comissao(1, "Alan Ferreira", "1000.00", StatusLancamento.PENDENTE, null),
                comissao(2, "Beatriz Ramos", "4000.00", StatusLancamento.PENDENTE, null),
                comissao(3, "Caio Monteiro", "2500.00", StatusLancamento.PENDENTE, null));

        assertThat(ComissaoService.agrupar(itens, Map.of()))
                .extracting(ComissaoVendedorResponse::vendedor)
                .containsExactly("Beatriz Ramos", "Caio Monteiro", "Alan Ferreira");
    }

    @Test
    void lancamentoSemVendedor_ficaNoGrupoTravessao_eSemVendaNaoSomaFaturamento() {
        List<ComissaoVendedorResponse> grupos = ComissaoService.agrupar(
                List.of(comissao(1, null, "300.00", StatusLancamento.PENDENTE, null)), Map.of());

        assertThat(grupos).singleElement().satisfies(g -> {
            assertThat(g.vendedor()).isEqualTo("—");
            assertThat(g.faturamento()).isEqualByComparingTo("0.00");
            assertThat(g.gerada()).isEqualByComparingTo("300.00");
        });
    }

    @Test
    void semComissoes_devolveListaVazia() {
        assertThat(ComissaoService.agrupar(List.of(), Map.of())).isEmpty();
    }
}
