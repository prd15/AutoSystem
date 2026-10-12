package br.com.autosystem.configuracao;

import br.com.autosystem.IntegracaoTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V13: limites das decisoes do P.O. nas Configuracoes e correcao das cotas com lance fixo antigo.
// Roda as migrations num schema proprio ate a V12, semeia no formato antigo e aplica a V13 por cima.
class MigracaoV13LimitesTest extends IntegracaoTest {

    private static final String SCHEMA = "migracao_v13";

    @Autowired
    DataSource dataSource;

    @AfterEach
    void apagarSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private Flyway flyway(String alvo) {
        return Flyway.configure()
                .dataSource(dataSource)
                .schemas(SCHEMA)
                .locations("classpath:db/migration")
                .target(alvo)
                .load();
    }

    private void cota(int numero, String grupo, String carta, String tipoLance, String valorLance) {
        jdbc.update("""
                INSERT INTO migracao_v13.consorcios (numero_cota, cliente_id, administradora, grupo, valor_carta,
                    taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
                    data_adesao, status, tipo_lance, valor_lance)
                SELECT ?, c.id, 'AutoSystem Consórcios', ?, ?, 17.00, 2.00, 0.00, 142800.00, 80, 1785.00,
                       DATE '2026-09-05', 'ativo', ?, ?
                FROM migracao_v13.clientes c""",
                numero, grupo, new BigDecimal(carta), tipoLance, valorLance == null ? null : new BigDecimal(valorLance));
    }

    @Test
    void configuracaoGanhaOsLimitesIniciaisDaDecisao() {
        flyway("13").migrate();

        Map<String, Object> c = jdbc.queryForMap("SELECT * FROM migracao_v13.configuracoes");
        assertThat((BigDecimal) c.get("comissao_maxima")).isEqualByComparingTo("10.00");
        assertThat(c.get("venda_dias_retroativos")).isEqualTo(30);
        assertThat((BigDecimal) c.get("venda_acrescimo_maximo")).isEqualByComparingTo("20.00");
        assertThat((BigDecimal) c.get("lance_fixo_minimo")).isEqualByComparingTo("20.00");
        assertThat((BigDecimal) c.get("lance_fixo_maximo")).isEqualByComparingTo("30.00");
        assertThat((BigDecimal) c.get("lance_embutido_maximo")).isEqualByComparingTo("30.00");
        // O prazo da primeira parcela ja existia (V4) e segue em 30 dias.
        assertThat(c.get("prazo_primeira_parcela")).isEqualTo(30);
    }

    @Test
    void faixaDoLanceFixoInvertida_eRecusadaPeloBanco() {
        flyway("13").migrate();

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE migracao_v13.configuracoes SET lance_fixo_minimo = 31.00, lance_fixo_maximo = 30.00"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // Antes da V12 o lance fixo era um valor livre. A V13 recalcula: percentual do grupo (25%) sobre a carta.
    @Test
    void cotaComLanceFixoAntigo_eRecalculadaPeloPercentualDoGrupo_eAsDemaisNaoMudam() {
        flyway("12").migrate();
        jdbc.update("""
                INSERT INTO migracao_v13.clientes (nome, cpf, telefone)
                VALUES ('Letícia Barbosa Faria', '98765432100', '21987710034')""");
        cota(11111, "GRP-2026-02", "120000.00", "fixo", "1000.00");
        cota(22222, "GRP-2026-02", "120000.00", "livre", "1000.00");
        cota(33333, "GRP-2026-02", "120000.00", "sem_lance", null);

        flyway("13").migrate();

        assertThat(lance(11111)).isEqualByComparingTo("30000.00");
        assertThat(lance(22222)).isEqualByComparingTo("1000.00");
        assertThat(lance(33333)).isNull();
    }

    private BigDecimal lance(int numero) {
        return jdbc.queryForObject("SELECT valor_lance FROM migracao_v13.consorcios WHERE numero_cota = ?",
                BigDecimal.class, numero);
    }
}
