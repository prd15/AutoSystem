package br.com.autosystem.consorcio;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V12: regras de lance no grupo e o tipo "embutido" na cota, conferidos direto no banco.
class MigracaoV12LanceTest extends IntegracaoTest {

    private Long cliente() {
        return jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Letícia Barbosa Faria', '98765432100', '21987710034') RETURNING id",
                Long.class);
    }

    private void inserirCota(Long cliente, int numero, String tipoLance, String valorLance) {
        jdbc.update("""
                INSERT INTO consorcios (numero_cota, cliente_id, administradora_id, grupo, valor_carta,
                    taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
                    data_adesao, vencimento_primeira_parcela, status, tipo_lance, valor_lance)
                VALUES (?, ?, ?, 'GRP-2026-02', 120000.00,
                    17.00, 2.00, 0.00, 142800.00, 80, 1785.00, DATE '2026-09-05', DATE '2026-09-05', 'ativo', ?, ?)""",
                numero, cliente, administradoraNosGrupos(), tipoLance,
                valorLance == null ? null : new BigDecimal(valorLance));
    }

    @Test
    void osCincoGruposGanhamLanceFixoETetoDoEmbutido() {
        List<Map<String, Object>> grupos = jdbc.queryForList(
                "SELECT codigo, lance_fixo_percentual, lance_embutido_maximo FROM consorcio_grupos ORDER BY codigo");

        assertThat(grupos).hasSize(5);
        assertThat(grupos).allSatisfy(g -> {
            assertThat((BigDecimal) g.get("lance_fixo_percentual")).isEqualByComparingTo("25.00");
            assertThat((BigDecimal) g.get("lance_embutido_maximo")).isEqualByComparingTo("30.00");
        });
    }

    // O valor inicial serviu so para os grupos que ja existiam: grupo novo diz os proprios percentuais.
    @Test
    void grupoNovoSemPercentuaisDeLance_eRecusado() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO consorcio_grupos (codigo, descricao, limite_carta, taxa_administracao, fundo_reserva, seguro)
                VALUES ('GRP-TESTE', 'Sem regra de lance', 50000.00, 15.00, 2.00, 0.00)"""))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void percentualDeLanceForaDaFaixa_eRecusado() {
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE consorcio_grupos SET lance_embutido_maximo = 100.01 WHERE codigo = 'GRP-2026-01'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE consorcio_grupos SET lance_fixo_percentual = 0 WHERE codigo = 'GRP-2026-01'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void cotaAceitaTipoEmbutido_eRecusaTipoForaDaLista() {
        Long cliente = cliente();

        inserirCota(cliente, 11111, "embutido", "30000.00");

        assertThat(jdbc.queryForObject("SELECT tipo_lance FROM consorcios WHERE numero_cota = 11111", String.class))
                .isEqualTo("embutido");
        assertThatThrownBy(() -> inserirCota(cliente, 22222, "parcelado", "30000.00"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void lanceEmbutidoSemValor_continuaRecusadoPelaRegraDeCoerencia() {
        Long cliente = cliente();

        assertThatThrownBy(() -> inserirCota(cliente, 33333, "embutido", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
