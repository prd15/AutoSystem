package br.com.autosystem.financeiro;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SeedFinanceiroDevTest extends IntegracaoTest {

    private String seedSql;

    @BeforeEach
    void aplicarSeedDeDesenvolvimento() throws IOException {
        seedSql = new ClassPathResource("db/dev/afterMigrate.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        jdbc.execute(seedSql);
    }

    @Test
    void reproduzOsLancamentosDoSeedFinanceiroDoFront() {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM lancamentos", Integer.class);
        Integer pagos = jdbc.queryForObject(
                "SELECT count(*) FROM lancamentos WHERE status = 'pago'", Integer.class);
        Integer pendentes = jdbc.queryForObject(
                "SELECT count(*) FROM lancamentos WHERE status = 'pendente'", Integer.class);

        Map<String, Integer> porCategoria = jdbc.query(
                "SELECT categoria, count(*) AS quantidade FROM lancamentos GROUP BY categoria",
                rs -> {
                    var resultado = new java.util.HashMap<String, Integer>();
                    while (rs.next()) {
                        resultado.put(rs.getString("categoria"), rs.getInt("quantidade"));
                    }
                    return resultado;
                });

        assertThat(total).isEqualTo(59);
        assertThat(pagos).isEqualTo(51);
        assertThat(pendentes).isEqualTo(8);
        assertThat(porCategoria).containsExactlyInAnyOrderEntriesOf(Map.of(
                "venda", 4,
                "comissao", 4,
                "compra_veiculo", 12,
                "despesa_fixa", 18,
                "marketing", 6,
                "oficina", 8,
                "impostos", 6,
                "outros", 1));

        BigDecimal compraCivic = jdbc.queryForObject("""
                SELECT l.valor
                FROM lancamentos l
                JOIN veiculos v ON v.id = l.veiculo_id
                WHERE l.categoria = 'compra_veiculo' AND v.placa = 'RKA2B31'
                """, BigDecimal.class);
        assertThat(compraCivic).isEqualByComparingTo("103900.00");

        Integer pagamentosInvalidos = jdbc.queryForObject("""
                SELECT count(*) FROM lancamentos
                WHERE (status = 'pago' AND (pago_em IS NULL OR forma IS NULL))
                   OR (status = 'pendente' AND pago_em IS NOT NULL)
                """, Integer.class);
        assertThat(pagamentosInvalidos).isZero();
    }

    @Test
    void podeExecutarOSeedNovamenteSemDuplicarDados() {
        jdbc.execute(seedSql);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM veiculos", Integer.class)).isEqualTo(15);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM clientes", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vendas", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lancamentos", Integer.class)).isEqualTo(59);
    }
}
