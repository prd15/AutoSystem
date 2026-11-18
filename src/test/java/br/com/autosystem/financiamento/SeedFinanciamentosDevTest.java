package br.com.autosystem.financiamento;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Seed de dev (db/dev/afterMigrate.sql): os 3 contratos do front, com a parcela calculada no SQL
// igual à do servidor (Tabela Price), cada um pagando a venda do proprio veiculo. Mesmo padrão do
// SeedFinanceiroDevTest.
class SeedFinanciamentosDevTest extends IntegracaoTest {

    private String seedSql;

    @BeforeEach
    void aplicarSeedDeDesenvolvimento() throws IOException {
        seedSql = new ClassPathResource("db/dev/afterMigrate.sql").getContentAsString(StandardCharsets.UTF_8);
        jdbc.execute(seedSql);
    }

    @Test
    void reproduzOsContratosDoFront_comParcelaETotalDoServidor() {
        List<Map<String, Object>> contratos = jdbc.queryForList("""
                SELECT v.placa, f.nome AS vendedor, fi.valor_financiado, fi.taxa_mensal, fi.parcelas,
                       fi.valor_parcela, fi.valor_total_financiamento, fi.status, fi.primeira_parcela_paga_em
                FROM financiamentos fi
                JOIN veiculos v ON v.id = fi.veiculo_id
                LEFT JOIN funcionarios f ON f.id = fi.vendedor_id
                ORDER BY v.placa""");

        assertThat(contratos).extracting(c -> c.get("placa")).containsExactly("GTR3E18", "HJK2Q45", "SDF4J77");
        assertThat(contratos).extracting(c -> c.get("vendedor"))
                .containsExactly("Alan Ferreira", "Beatriz Ramos", "Patrícia Gomes");
        // V18: acompanhados ate a 1a parcela, um em cada situacao (o GTR3E18 com a 1a parcela vencida).
        assertThat(contratos).extracting(c -> c.get("status"))
                .containsExactly("aguardando_primeira_parcela", "primeira_parcela_paga", "aguardando_primeira_parcela");
        assertThat(contratos.get(1).get("primeira_parcela_paga_em")).isNotNull();
        // Os que aguardam nascem com o desconto das Configuracoes (5%); o ja pago e historico, sem desconto.
        assertThat(jdbc.queryForList("""
                SELECT desconto_primeira_parcela FROM financiamentos fi JOIN veiculos v ON v.id = fi.veiculo_id
                ORDER BY v.placa""", BigDecimal.class))
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("5"), BigDecimal.ZERO, new BigDecimal("5"));

        for (Map<String, Object> c : contratos) {
            int n = (Integer) c.get("parcelas");
            BigDecimal parcela = TabelaPrice.parcelaDoContrato(
                    (BigDecimal) c.get("valor_financiado"), (BigDecimal) c.get("taxa_mensal"), n);
            assertThat((BigDecimal) c.get("valor_parcela")).isEqualByComparingTo(parcela);
            assertThat((BigDecimal) c.get("valor_total_financiamento"))
                    .isEqualByComparingTo(TabelaPrice.totalDoContrato(parcela, n));
        }
    }

    // Os tres carros do seed foram vendidos pelo proprio contrato: nenhum fica vendido a vista com um
    // contrato ativo que venda nenhuma usa (o HB20 ficava assim), e a entrada no caixa diz o mesmo.
    @Test
    void cadaContratoEOPagamentoDaVendaDoProprioVeiculo() {
        List<Map<String, Object>> vendas = jdbc.queryForList("""
                SELECT ve.placa, v.forma_pagamento, l.forma AS forma_no_caixa
                FROM financiamentos fi
                JOIN veiculos ve ON ve.id = fi.veiculo_id
                LEFT JOIN vendas v ON v.financiamento_id = fi.id AND v.veiculo_id = fi.veiculo_id
                LEFT JOIN lancamentos l ON l.venda_id = v.id AND l.categoria = 'venda'
                ORDER BY ve.placa""");

        assertThat(vendas).extracting(v -> v.get("placa")).containsExactly("GTR3E18", "HJK2Q45", "SDF4J77");
        assertThat(vendas).allSatisfy(v -> {
            assertThat(v.get("forma_pagamento")).isEqualTo("financiamento");
            assertThat(v.get("forma_no_caixa")).isEqualTo("financiamento");
        });
    }

    // V18: cada contrato aponta para um banco parceiro ativo, com nome ficticio.
    @Test
    void cadaContratoTemUmBancoParceiroAtivo() {
        List<Map<String, Object>> bancos = jdbc.queryForList("""
                SELECT v.placa, p.nome, p.tipo, p.ativo
                FROM financiamentos fi
                JOIN veiculos v ON v.id = fi.veiculo_id
                JOIN parceiros p ON p.id = fi.banco_id
                ORDER BY v.placa""");

        assertThat(bancos).extracting(b -> b.get("nome"))
                .containsExactly("Banco Serra Azul", "Banco Aurora", "Banco Horizonte");
        assertThat(bancos).allSatisfy(b -> {
            assertThat(b.get("tipo")).isEqualTo("banco");
            assertThat(b.get("ativo")).isEqualTo(true);
        });
    }

    @Test
    void podeExecutarOSeedNovamenteSemDuplicarContratos() {
        jdbc.execute(seedSql);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM financiamentos", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM parceiros WHERE tipo = 'banco'", Integer.class)).isEqualTo(4);
    }
}
