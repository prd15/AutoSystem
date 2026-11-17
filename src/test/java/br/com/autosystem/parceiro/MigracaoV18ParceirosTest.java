package br.com.autosystem.parceiro;

import br.com.autosystem.IntegracaoTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V18: o historico vira instituicoes parceiras e passa a ser acompanhado so ate a 1a parcela, sem perda de
// dados. Roda as migrations num schema proprio ate a V17, semeia no formato antigo e aplica a V18 por cima.
class MigracaoV18ParceirosTest extends IntegracaoTest {

    private static final String SCHEMA = "migracao_v18";

    @Autowired
    DataSource dataSource;

    private Flyway flyway(String alvo) {
        return Flyway.configure()
                .dataSource(dataSource)
                .schemas(SCHEMA)
                .locations("classpath:db/migration")
                .target(alvo)
                .load();
    }

    @BeforeEach
    void historicoNoFormatoAntigo() {
        flyway("17").migrate();
        jdbc.update("""
                INSERT INTO migracao_v18.clientes (nome, cpf, telefone) VALUES
                    ('Cliente A', '52998224725', '34999990000'), ('Cliente B', '11144477735', '34999990000')""");
        for (String placa : new String[] {"AAA1A11", "BBB1B11", "CCC1C11", "DDD1D11", "EEE1E11"}) {
            jdbc.update("""
                    INSERT INTO migracao_v18.veiculos (marca, modelo, ano, cor, quilometragem, preco, placa)
                    VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, ?)""", placa);
        }
        // banco (texto), parcelas pagas e status antigo; "Itaú" aparece com caixa e espacos diferentes.
        contrato("AAA1A11", "Itaú", 0, "ativo");
        contrato("BBB1B11", "  itaú ", 2, "ativo");
        contrato("CCC1C11", "Banco do Brasil", 48, "quitado");
        contrato("DDD1D11", "BV Financeira", 0, "em_analise");
        contrato("EEE1E11", "BV Financeira", 0, "cancelado");
        // administradora (texto): duas cotas da Aurora e uma da Rota no GRP-2026-02; uma da Rota no GRP-2026-03.
        cota(11111, "Consórcio Aurora", "GRP-2026-02", "ativo");
        cota(22222, "consórcio aurora", "GRP-2026-02", "em_analise");
        cota(33333, "Rota Consórcios", "GRP-2026-02", "contemplado");
        cota(44444, "Rota Consórcios", "GRP-2026-03", "cancelado");
    }

    @AfterEach
    void apagarSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private void contrato(String placa, String banco, int pagas, String status) {
        jdbc.update("""
                INSERT INTO migracao_v18.financiamentos (cliente_id, veiculo_id, banco, valor_veiculo, entrada,
                    valor_financiado, parcelas, taxa_mensal, valor_parcela, valor_total_financiamento, inicio,
                    parcelas_pagas, status)
                SELECT (SELECT min(id) FROM migracao_v18.clientes), v.id, ?, 100000.00, 20000.00, 80000.00, 48,
                       0.0189, 2400.00, 115200.00, DATE '2026-10-05', ?, ?
                  FROM migracao_v18.veiculos v WHERE v.placa = ?""", banco, pagas, status, placa);
    }

    private void cota(int numero, String administradora, String grupo, String status) {
        jdbc.update("""
                INSERT INTO migracao_v18.consorcios (numero_cota, cliente_id, administradora, grupo, valor_carta,
                    taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
                    data_adesao, status, tipo_lance)
                VALUES (?, (SELECT max(id) FROM migracao_v18.clientes), ?, ?, 100000.00, 17.00, 2.00, 0.00,
                    119000.00, 80, 1487.50, DATE '2026-09-05', ?, 'sem_lance')""", numero, administradora, grupo, status);
    }

    @Test
    void textosDeBancoEAdministradora_viramParceiros_umPorNome() {
        flyway("18").migrate();

        // Uma por nome, com a grafia mais usada (no empate, a do registro mais antigo): "Itaú", nao "itaú".
        assertThat(jdbc.queryForList("SELECT tipo || ':' || nome FROM migracao_v18.parceiros", String.class))
                .containsExactlyInAnyOrder("administradora:Consórcio Aurora", "administradora:Rota Consórcios",
                        "banco:BV Financeira", "banco:Banco do Brasil", "banco:Itaú");
        assertThat(jdbc.queryForList("""
                SELECT v.placa || ':' || p.nome FROM migracao_v18.financiamentos f
                  JOIN migracao_v18.veiculos v ON v.id = f.veiculo_id
                  JOIN migracao_v18.parceiros p ON p.id = f.banco_id
                 ORDER BY v.placa""", String.class)).containsExactly("AAA1A11:Itaú", "BBB1B11:Itaú",
                "CCC1C11:Banco do Brasil", "DDD1D11:BV Financeira", "EEE1E11:BV Financeira");
        assertThat(jdbc.queryForList("""
                SELECT c.numero_cota || ':' || p.nome FROM migracao_v18.consorcios c
                  JOIN migracao_v18.parceiros p ON p.id = c.administradora_id
                 ORDER BY c.numero_cota""", String.class)).containsExactly("11111:Consórcio Aurora",
                "22222:Consórcio Aurora", "33333:Rota Consórcios", "44444:Rota Consórcios");
    }

    // Grupo fica com a administradora mais frequente nas cotas dele; grupo sem cotas fica sem (o admin vincula).
    @Test
    void grupos_ficamComAAdministradoraMaisFrequente_eSemCotasFicamSem() {
        flyway("18").migrate();

        List<Map<String, Object>> grupos = jdbc.queryForList("""
                SELECT g.codigo, p.nome FROM migracao_v18.consorcio_grupos g
                  LEFT JOIN migracao_v18.parceiros p ON p.id = g.administradora_id
                 ORDER BY g.codigo""");
        assertThat(grupos).extracting(g -> g.get("codigo") + ":" + g.get("nome")).containsExactly(
                "GRP-2026-01:null", "GRP-2026-02:Consórcio Aurora", "GRP-2026-03:Rota Consórcios",
                "GRP-2026-04:null", "GRP-2026-05:null");
    }

    // Com parcela paga ou quitado -> 1a parcela paga; ativo sem parcela -> aguardando; os demais iguais.
    // parcelas_pagas fica como registro.
    @Test
    void statusDoFinanciamento_convertidoSemPerderAsParcelasPagas() {
        flyway("18").migrate();

        assertThat(jdbc.queryForList("""
                SELECT v.placa || ':' || f.status || ':' || f.parcelas_pagas FROM migracao_v18.financiamentos f
                  JOIN migracao_v18.veiculos v ON v.id = f.veiculo_id ORDER BY v.placa""", String.class))
                .containsExactly("AAA1A11:aguardando_primeira_parcela:0", "BBB1B11:primeira_parcela_paga:2",
                        "CCC1C11:primeira_parcela_paga:48", "DDD1D11:em_analise:0", "EEE1E11:cancelado:0");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM migracao_v18.financiamentos
                 WHERE desconto_primeira_parcela <> 0 OR primeira_parcela_paga_em IS NOT NULL""", Integer.class))
                .isZero();
    }

    // Status da cota iguais (as ativas ja estavam pagando); vencimento da 1a parcela = adesao.
    @Test
    void cotas_mantemOStatus_eVencemNaAdesao() {
        flyway("18").migrate();

        assertThat(jdbc.queryForList("""
                SELECT numero_cota || ':' || status || ':' || vencimento_primeira_parcela
                  FROM migracao_v18.consorcios ORDER BY numero_cota""", String.class)).containsExactly(
                "11111:ativo:2026-09-05", "22222:em_analise:2026-09-05", "33333:contemplado:2026-09-05",
                "44444:cancelado:2026-09-05");
    }

    @Test
    void configuracoes_comecamCom5PorCentoDeDesconto_eOBancoSeguraAsRegras() {
        flyway("18").migrate();

        Map<String, Object> cfg = jdbc.queryForMap("""
                SELECT desconto_primeira_parcela_financiamento AS f, desconto_primeira_parcela_consorcio AS c
                  FROM migracao_v18.configuracoes""");
        assertThat((BigDecimal) cfg.get("f")).isEqualByComparingTo("5.00");
        assertThat((BigDecimal) cfg.get("c")).isEqualByComparingTo("5.00");
        assertThatThrownBy(() -> jdbc.update("UPDATE migracao_v18.configuracoes SET desconto_primeira_parcela_consorcio = 10.01"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // quitado deixou de existir; nome repetido no mesmo tipo e recusado; a categoria subsidio entrou.
        assertThatThrownBy(() -> jdbc.update("UPDATE migracao_v18.financiamentos SET status = 'quitado'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO migracao_v18.parceiros (nome, tipo) VALUES ('ITAÚ', 'banco')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("""
                INSERT INTO migracao_v18.lancamentos (tipo, categoria, descricao, valor, vencimento)
                VALUES ('saida', 'subsidio', 'Subsídio da 1ª parcela', 10.00, DATE '2026-11-17')""");
    }
}
