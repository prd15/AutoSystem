package br.com.autosystem.consorcio;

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

// Seed de dev (db/dev/afterMigrate.sql): as 2 cotas do front, cada uma num grupo cujo limite e
// taxas batem com os valores, e com o plano igual ao que o servidor calcula.
class SeedConsorciosDevTest extends IntegracaoTest {

    private String seedSql;

    @BeforeEach
    void aplicarSeedDeDesenvolvimento() throws IOException {
        seedSql = new ClassPathResource("db/dev/afterMigrate.sql").getContentAsString(StandardCharsets.UTF_8);
        jdbc.execute(seedSql);
    }

    @Test
    void reproduzAsCotasDoFront_consistentesComOGrupo() {
        List<Map<String, Object>> cotas = jdbc.queryForList("""
                SELECT c.numero_cota, f.nome AS vendedor, c.valor_carta, c.parcelas, c.valor_total_plano,
                       c.valor_parcela, c.status, c.valor_lance, v.placa,
                       c.taxa_administracao, c.fundo_reserva, c.seguro,
                       g.limite_carta, g.taxa_administracao AS g_adm, g.fundo_reserva AS g_fundo, g.seguro AS g_seguro
                FROM consorcios c
                JOIN consorcio_grupos g ON g.codigo = c.grupo
                LEFT JOIN funcionarios f ON f.id = c.vendedor_id
                LEFT JOIN veiculos v ON v.id = c.veiculo_id
                WHERE c.numero_cota IN (18427, 57361)
                ORDER BY c.numero_cota""");

        assertThat(cotas).extracting(c -> c.get("numero_cota")).containsExactly(18427, 57361);
        assertThat(cotas).extracting(c -> c.get("vendedor")).containsExactly("Beatriz Ramos", "Patrícia Gomes");
        assertThat(cotas).extracting(c -> c.get("valor_parcela"))
                .usingElementComparator((a, b) -> ((BigDecimal) a).compareTo((BigDecimal) b))
                .containsExactly(new BigDecimal("1785.00"), new BigDecimal("1800.00"));

        for (Map<String, Object> c : cotas) {
            BigDecimal carta = (BigDecimal) c.get("valor_carta");
            assertThat(carta).isLessThanOrEqualTo((BigDecimal) c.get("limite_carta"));
            assertThat((BigDecimal) c.get("taxa_administracao")).isEqualByComparingTo((BigDecimal) c.get("g_adm"));
            assertThat((BigDecimal) c.get("fundo_reserva")).isEqualByComparingTo((BigDecimal) c.get("g_fundo"));
            assertThat((BigDecimal) c.get("seguro")).isEqualByComparingTo((BigDecimal) c.get("g_seguro"));

            PlanoConsorcio plano = PlanoConsorcio.calcular(carta, (BigDecimal) c.get("g_adm"),
                    (BigDecimal) c.get("g_fundo"), (BigDecimal) c.get("g_seguro"), (Integer) c.get("parcelas"));
            assertThat((BigDecimal) c.get("valor_total_plano")).isEqualByComparingTo(plano.valorTotalPlano());
            assertThat((BigDecimal) c.get("valor_parcela")).isEqualByComparingTo(plano.valorParcela());
        }

        Map<String, Object> contemplada = cotas.get(1);
        assertThat(contemplada.get("status")).isEqualTo("contemplado");
        assertThat((BigDecimal) contemplada.get("valor_lance")).isEqualByComparingTo("30000.00");
        assertThat(contemplada.get("placa")).isEqualTo("ASD7P83");
    }

    // V18: acompanhadas ate a 1a parcela. As duas do front ja passaram dela (ativa e contemplada, com a data do
    // pagamento) e a terceira aguarda, para a tela mostrar a confirmacao.
    @Test
    void cotasAcompanhadasAteAPrimeiraParcela() {
        List<Map<String, Object>> cotas = jdbc.queryForList("""
                SELECT numero_cota, status, data_adesao, vencimento_primeira_parcela, primeira_parcela_paga_em
                FROM consorcios ORDER BY numero_cota""");

        assertThat(cotas).extracting(c -> c.get("numero_cota")).containsExactly(18427, 30518, 57361);
        assertThat(cotas).extracting(c -> c.get("status"))
                .containsExactly("ativo", "aguardando_primeira_parcela", "contemplado");
        assertThat(cotas.get(1).get("primeira_parcela_paga_em")).isNull();
        assertThat(cotas.get(0).get("primeira_parcela_paga_em")).isNotNull();
        assertThat(cotas).allSatisfy(c -> assertThat(c.get("vencimento_primeira_parcela")).isNotNull());
        assertThat(jdbc.queryForList("SELECT desconto_primeira_parcela FROM consorcios ORDER BY numero_cota",
                BigDecimal.class)).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(BigDecimal.ZERO, new BigDecimal("5"), BigDecimal.ZERO);
    }

    // V18: os grupos pertencem aos proprios bancos parceiros, cadastrados tambem como administradora (ajuste
    // combinado com a equipe em 19/11/2026), e cada cota a administradora do grupo.
    @Test
    void gruposECotasComAdministradoraParceira() {
        assertThat(jdbc.queryForList("""
                SELECT g.codigo || ':' || p.nome FROM consorcio_grupos g JOIN parceiros p ON p.id = g.administradora_id
                ORDER BY g.codigo""", String.class))
                .containsExactly("GRP-2026-01:Banco Aurora", "GRP-2026-02:Banco Aurora",
                        "GRP-2026-03:Banco Serra Azul", "GRP-2026-04:Banco Horizonte", "GRP-2026-05:Banco Horizonte");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM consorcios c JOIN consorcio_grupos g ON g.codigo = c.grupo
                 WHERE c.administradora_id <> g.administradora_id""", Integer.class)).isZero();
    }

    // O consorcio oferece os mesmos bancos ativos do financiamento, sem CNPJ repetido e sem as administradoras
    // separadas de antes.
    @Test
    void administradorasSaoOsBancosAtivosDoFinanciamento() {
        List<String> bancos = jdbc.queryForList(
                "SELECT nome FROM parceiros WHERE tipo = 'banco' AND ativo ORDER BY nome", String.class);
        assertThat(jdbc.queryForList(
                "SELECT nome FROM parceiros WHERE tipo = 'administradora' AND ativo ORDER BY nome", String.class))
                .isEqualTo(bancos)
                .containsExactly("Banco Aurora", "Banco Horizonte", "Banco Serra Azul");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM parceiros WHERE tipo = 'administradora' AND cnpj IS NOT NULL", Integer.class))
                .isZero();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM parceiros WHERE nome LIKE 'Cons%' OR nome LIKE 'Rota%'", Integer.class))
                .isZero();
    }

    @Test
    void podeExecutarOSeedNovamenteSemDuplicarCotas() {
        jdbc.execute(seedSql);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM consorcios", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM parceiros", Integer.class)).isEqualTo(7);
    }

    // Base que ja tem dados: o seed nao altera, inativa nem revincula o que existe; so completa o que falta.
    @Test
    void naoMexeEmParceiroNemGrupoQueJaExistem() {
        jdbc.execute("UPDATE consorcio_grupos SET administradora_id = NULL WHERE codigo = 'GRP-2026-05'");
        Long existente = jdbc.queryForObject("""
                INSERT INTO parceiros (nome, tipo, ativo) VALUES ('Administradora Existente', 'administradora', TRUE)
                RETURNING id""", Long.class);
        jdbc.update("UPDATE consorcio_grupos SET administradora_id = ? WHERE codigo = 'GRP-2026-01'", existente);
        jdbc.execute("UPDATE parceiros SET ativo = FALSE WHERE tipo = 'administradora' AND nome = 'Banco Serra Azul'");

        jdbc.execute(seedSql);

        assertThat(jdbc.queryForList("""
                SELECT g.codigo || ':' || p.nome FROM consorcio_grupos g JOIN parceiros p ON p.id = g.administradora_id
                 WHERE g.codigo IN ('GRP-2026-01', 'GRP-2026-05') ORDER BY g.codigo""", String.class))
                .containsExactly("GRP-2026-01:Administradora Existente", "GRP-2026-05:Banco Horizonte");
        assertThat(jdbc.queryForObject(
                "SELECT ativo FROM parceiros WHERE tipo = 'administradora' AND nome = 'Banco Serra Azul'", Boolean.class))
                .isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM parceiros WHERE tipo = 'administradora'", Integer.class))
                .isEqualTo(4);
    }
}
