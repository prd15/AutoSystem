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
// igual à do servidor (Tabela Price). Mesmo padrão do SeedFinanceiroDevTest.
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
                       fi.valor_parcela, fi.valor_total_financiamento, fi.parcelas_pagas, fi.status
                FROM financiamentos fi
                JOIN veiculos v ON v.id = fi.veiculo_id
                LEFT JOIN funcionarios f ON f.id = fi.vendedor_id
                ORDER BY v.placa""");

        assertThat(contratos).extracting(c -> c.get("placa")).containsExactly("GTR3E18", "HJK2Q45", "SDF4J77");
        assertThat(contratos).extracting(c -> c.get("vendedor"))
                .containsExactly("Alan Ferreira", "Beatriz Ramos", "Patrícia Gomes");
        assertThat(contratos).extracting(c -> c.get("parcelas_pagas")).containsExactly(1, 3, 1);
        assertThat(contratos).allSatisfy(c -> assertThat(c.get("status")).isEqualTo("ativo"));

        for (Map<String, Object> c : contratos) {
            int n = (Integer) c.get("parcelas");
            BigDecimal parcela = TabelaPrice.parcelaDoContrato(
                    (BigDecimal) c.get("valor_financiado"), (BigDecimal) c.get("taxa_mensal"), n);
            assertThat((BigDecimal) c.get("valor_parcela")).isEqualByComparingTo(parcela);
            assertThat((BigDecimal) c.get("valor_total_financiamento"))
                    .isEqualByComparingTo(TabelaPrice.totalDoContrato(parcela, n));
        }
    }

    @Test
    void podeExecutarOSeedNovamenteSemDuplicarContratos() {
        jdbc.execute(seedSql);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM financiamentos", Integer.class)).isEqualTo(3);
    }
}
