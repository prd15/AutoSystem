package br.com.autosystem.financeiro;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.financeiro.dto.FluxoMensalResponse;
import br.com.autosystem.financeiro.dto.ResumoFinanceiroResponse;
import br.com.autosystem.financeiro.dto.SaidaPorCategoriaResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Semantica das agregacoes financeiras (resumo/fluxo/saidas). Assimetria do resumo: pagos do
// periodo x TODOS os pendentes.
class FinanceiroIntegrationTest extends IntegracaoTest {

    @Autowired
    FinanceiroService service;
    @Autowired
    LancamentoRepository repository;

    private final LocalDate mesAtual = LocalDate.now().withDayOfMonth(1);

    @BeforeEach
    void seed() {
        // Pagos no mes atual (entram em entradas/saidas e no fluxo do mes corrente).
        pago(TipoLancamento.ENTRADA, CategoriaLancamento.VENDA, "5000.00", mesAtual.plusDays(9));
        pago(TipoLancamento.SAIDA, CategoriaLancamento.MARKETING, "1200.00", mesAtual.plusDays(9));
        pago(TipoLancamento.SAIDA, CategoriaLancamento.OFICINA, "2000.00", mesAtual.plusDays(4));
        // Pendentes: um a receber e um a pagar no futuro, e um atrasado (vencimento no passado).
        pendente(TipoLancamento.SAIDA, CategoriaLancamento.IMPOSTOS, "3200.00", LocalDate.of(2999, 1, 1));
        pendente(TipoLancamento.ENTRADA, CategoriaLancamento.OUTROS, "400.00", LocalDate.of(2999, 1, 1));
        pendente(TipoLancamento.SAIDA, CategoriaLancamento.OFICINA, "750.00", LocalDate.of(2000, 1, 1));
    }

    private void pago(TipoLancamento tipo, CategoriaLancamento cat, String valor, LocalDate data) {
        Lancamento l = base(tipo, cat, valor, data);
        l.setStatus(StatusLancamento.PAGO);
        l.setPagoEm(data);
        l.setForma(FormaPagamento.PIX);
        repository.save(l);
    }

    private void pendente(TipoLancamento tipo, CategoriaLancamento cat, String valor, LocalDate vencimento) {
        Lancamento l = base(tipo, cat, valor, vencimento);
        l.setStatus(StatusLancamento.PENDENTE);
        repository.save(l);
    }

    private Lancamento base(TipoLancamento tipo, CategoriaLancamento cat, String valor, LocalDate vencimento) {
        Lancamento l = new Lancamento();
        l.setTipo(tipo);
        l.setCategoria(cat);
        l.setDescricao(cat.getRotulo());
        l.setValor(new BigDecimal(valor));
        l.setVencimento(vencimento);
        return l;
    }

    @Test
    void resumo_pagosDoPeriodo_eTodosOsPendentes() {
        LocalDate fim = mesAtual.plusMonths(1).minusDays(1);
        ResumoFinanceiroResponse r = service.resumo(mesAtual, fim);

        assertThat(r.entradas()).isEqualByComparingTo("5000.00");
        assertThat(r.saidas()).isEqualByComparingTo("3200.00");   // 1200 + 2000
        assertThat(r.saldo()).isEqualByComparingTo("1800.00");
        assertThat(r.aReceber()).isEqualByComparingTo("400.00");  // todos pendentes entrada
        assertThat(r.aPagar()).isEqualByComparingTo("3950.00");   // 3200 + 750 (ignora periodo)
        assertThat(r.atrasados()).isEqualTo(1);                   // só o de 2000
        assertThat(r.pendentes()).isEqualTo(3);
        assertThat(r.previstoEntradas()).isEqualByComparingTo("5000.00");
        assertThat(r.previstoSaidas()).isEqualByComparingTo("3200.00");
    }

    @Test
    void saidasPorCategoria_soPagasDoPeriodo_ordenadasDesc() {
        LocalDate fim = mesAtual.plusMonths(1).minusDays(1);
        List<SaidaPorCategoriaResponse> saidas = service.saidasPorCategoria(mesAtual, fim);

        assertThat(saidas).hasSize(2);
        assertThat(saidas.get(0).categoria()).isEqualTo(CategoriaLancamento.OFICINA);
        assertThat(saidas.get(0).valor()).isEqualByComparingTo("2000.00");
        assertThat(saidas.get(1).categoria()).isEqualTo(CategoriaLancamento.MARKETING);
    }

    @Test
    void fluxoMensal_ultimoMes_temMovimentoEAcumulado() {
        List<FluxoMensalResponse> fluxo = service.fluxoMensal(6);

        assertThat(fluxo).hasSize(6);
        FluxoMensalResponse atual = fluxo.get(5); // mês corrente é o último
        assertThat(atual.entradas()).isEqualByComparingTo("5000.00");
        assertThat(atual.saidas()).isEqualByComparingTo("3200.00");
        assertThat(atual.saldo()).isEqualByComparingTo("1800.00");
        // Só o mês atual teve movimento nesta massa -> acumulado ao fim = 1800.
        assertThat(atual.acumulado()).isEqualByComparingTo("1800.00");
    }
}
