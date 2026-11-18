package br.com.autosystem.relatorio;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.relatorio.dto.RankingVendedor;
import br.com.autosystem.relatorio.dto.RelatorioResponse;
import br.com.autosystem.relatorio.dto.VendasPorPagamento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// Agregacoes do GET /api/relatorios num Postgres real: periodo inclusivo, estoque sem periodo,
// ranking casado por vendedor_id (nunca pelo nome) e as 3 formas de pagamento sempre presentes.
class RelatorioServiceIntegrationTest extends IntegracaoTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 9, 15);

    @Autowired
    RelatorioService service;

    private Long veiculo(String status, String preco) {
        return jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, status)
                VALUES ('Marca', 'Modelo', 2022, 'Prata', 1000, CAST(? AS numeric), ?)
                RETURNING id""", Long.class, preco, status);
    }

    private Long cliente() {
        return jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone)
                VALUES ('Cliente', lpad(CAST(nextval(pg_get_serial_sequence('clientes', 'id')) AS text), 11, '0'), '34999990000')
                RETURNING id""", Long.class);
    }

    private Long funcionario(String nome, String cargo, String comissao, String status) {
        return jdbc.queryForObject("""
                INSERT INTO funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES (?, lpad(CAST(nextval(pg_get_serial_sequence('funcionarios', 'id')) AS text), 11, '0'),
                        '34999990000', ?, CAST(? AS numeric), ?, DATE '2025-01-01')
                RETURNING id""", Long.class, nome, cargo, comissao, status);
    }

    // Venda gravada direto no banco: o relatorio so le, e assim o teste nao depende das regras do POST.
    // Financiamento e consorcio ganham o contrato/cota minimo que a V11 exige (venda_forma_coerente).
    private void venda(Long vendedorId, String valor, LocalDate data, String forma) {
        Long veiculo = veiculo("vendido", valor);
        Long cliente = cliente();
        Long financiamento = "financiamento".equals(forma) ? jdbc.queryForObject("""
                INSERT INTO financiamentos (cliente_id, veiculo_id, banco_id, valor_veiculo, entrada, valor_financiado,
                    parcelas, taxa_mensal, valor_parcela, valor_total_financiamento, inicio, status)
                VALUES (?, ?, ?, CAST(? AS numeric), 0, CAST(? AS numeric), 12, 0.01, 1, 12, ?, 'aguardando_primeira_parcela')
                RETURNING id""", Long.class, cliente, veiculo, bancoParceiro(), valor, valor, data) : null;
        Long consorcio = "consorcio".equals(forma) ? jdbc.queryForObject("""
                INSERT INTO consorcios (numero_cota, cliente_id, administradora_id, grupo, valor_carta,
                    taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
                    data_adesao, vencimento_primeira_parcela, status, veiculo_id)
                VALUES (10000 + CAST(? AS integer), ?, ?, 'GRP-2026-05', 300000, 20, 2, 0, 366000, 120, 3050,
                        ?, ?, 'encerrado', ?)
                RETURNING id""", Long.class, veiculo, cliente, administradoraNosGrupos(), data, data, veiculo) : null;
        jdbc.update("""
                INSERT INTO vendas (veiculo_id, cliente_id, vendedor_id, valor_venda, data_venda,
                    forma_pagamento, financiamento_id, consorcio_id)
                VALUES (?, ?, ?, CAST(? AS numeric), ?, ?, ?, ?)""",
                veiculo, cliente, vendedorId, valor, data, forma, financiamento, consorcio);
    }

    @Test
    void semVendas_devolveZerosComTodosOsVendedoresEAsTresFormas() {
        funcionario("Bruno", "vendedor", "1.50", "ativo");
        funcionario("Ana", "vendedor", "2.00", "ativo");
        funcionario("Gerente", "gerente", "0.00", "ativo");

        RelatorioResponse r = service.relatorio(null, null);

        assertThat(r.vendas()).isZero();
        assertThat(r.faturamento()).isEqualByComparingTo("0");
        assertThat(r.ticketMedio()).isEqualByComparingTo("0");
        assertThat(r.ranking())
                .extracting(RankingVendedor::nome, RankingVendedor::quantidade)
                .containsExactly(tuple("Ana", 0L), tuple("Bruno", 0L));
        assertThat(r.ranking()).allSatisfy(l -> assertThat(l.total()).isEqualByComparingTo("0"));
        assertThat(r.porPagamento())
                .extracting(VendasPorPagamento::forma, VendasPorPagamento::quantidade)
                .containsExactly(tuple("avista", 0L), tuple("financiamento", 0L), tuple("consorcio", 0L));
    }

    @Test
    void periodo_eInclusivoNasDuasPontas_eSemParametrosContaTudo() {
        Long ana = funcionario("Ana", "vendedor", "2.00", "ativo");
        venda(ana, "100.00", HOJE.minusDays(11), "avista");    // antes do periodo
        venda(ana, "200.00", HOJE.minusDays(10), "avista");    // borda inicial
        venda(ana, "300.00", HOJE.minusDays(5), "financiamento");
        venda(ana, "400.00", HOJE, "consorcio");               // borda final
        venda(ana, "500.00", HOJE.plusDays(1), "avista");      // depois do periodo

        RelatorioResponse periodo = service.relatorio(HOJE.minusDays(10), HOJE);
        assertThat(periodo.vendas()).isEqualTo(3);
        assertThat(periodo.faturamento()).isEqualByComparingTo("900.00");
        assertThat(periodo.ticketMedio()).isEqualByComparingTo("300.00");
        assertThat(periodo.porPagamento())
                .extracting(VendasPorPagamento::quantidade)
                .containsExactly(1L, 1L, 1L);

        assertThat(service.relatorio(null, null).vendas()).isEqualTo(5);
        assertThat(service.relatorio(HOJE, null).faturamento()).isEqualByComparingTo("900.00");
        assertThat(service.relatorio(null, HOJE.minusDays(10)).faturamento()).isEqualByComparingTo("300.00");
    }

    @Test
    void estoque_ignoraPeriodoEVendidos() {
        veiculo("disponivel", "100000.00");
        veiculo("reservado", "50000.00");
        Long ana = funcionario("Ana", "vendedor", "2.00", "ativo");
        venda(ana, "70000.00", HOJE, "avista"); // cria um veiculo vendido

        RelatorioResponse r = service.relatorio(HOJE.minusYears(5), HOJE.minusYears(4));

        assertThat(r.vendas()).isZero();
        assertThat(r.veiculosEmEstoque()).isEqualTo(2);
        assertThat(r.valorEstoque()).isEqualByComparingTo("150000.00");
    }

    @Test
    void ranking_casaPorIdIncluiInativosEOrdenaPorTotal() {
        Long alan1 = funcionario("Alan", "vendedor", "1.80", "ativo");
        Long alan2 = funcionario("Alan", "vendedor", "1.20", "ativo"); // homonimo: o nome nao decide
        Long bia = funcionario("Bia", "vendedor", "2.00", "inativo");
        funcionario("Caio", "vendedor", "1.50", "ativo");
        Long gerente = funcionario("Gerente", "gerente", "0.00", "ativo");

        venda(alan1, "1000.00", HOJE, "avista");
        venda(alan1, "500.00", HOJE, "financiamento");
        venda(alan2, "800.00", HOJE, "avista");
        venda(bia, "3000.00", HOJE, "consorcio");
        venda(alan2, "100.00", HOJE, "avista");
        venda(gerente, "9999.00", HOJE, "avista"); // fora do ranking (nao e vendedor)

        RelatorioResponse r = service.relatorio(null, null);

        assertThat(r.ranking())
                .extracting(RankingVendedor::vendedorId, RankingVendedor::nome,
                        RankingVendedor::quantidade, l -> l.total().toPlainString(), l -> l.comissao().toPlainString())
                .containsExactly(
                        tuple(bia, "Bia", 1L, "3000.00", "2.00"),
                        tuple(alan1, "Alan", 2L, "1500.00", "1.80"),
                        tuple(alan2, "Alan", 2L, "900.00", "1.20"),
                        tuple(r.ranking().get(3).vendedorId(), "Caio", 0L, "0", "1.50"));
        assertThat(r.vendas()).isEqualTo(6);
        assertThat(r.faturamento()).isEqualByComparingTo("15399.00");
    }

    @Test
    void ranking_empateNoTotalDesempataPeloNome() {
        Long zeca = funcionario("Zeca", "vendedor", "1.00", "ativo");
        Long ana = funcionario("Ana", "vendedor", "1.00", "ativo");
        venda(zeca, "500.00", HOJE, "avista");
        venda(ana, "500.00", HOJE, "avista");

        assertThat(service.relatorio(null, null).ranking())
                .extracting(RankingVendedor::nome)
                .containsExactly("Ana", "Zeca");
    }

    @Test
    void ticketMedio_arredondaEmDuasCasas() {
        Long ana = funcionario("Ana", "vendedor", "1.00", "ativo");
        venda(ana, "100.00", HOJE, "avista");
        venda(ana, "100.01", HOJE, "avista");

        assertThat(service.relatorio(null, null).ticketMedio()).isEqualByComparingTo("100.01");
    }
}
