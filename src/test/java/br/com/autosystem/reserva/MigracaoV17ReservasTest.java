package br.com.autosystem.reserva;

import br.com.autosystem.IntegracaoTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import javax.sql.DataSource;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// V17: tabela de reservas, prazo nas Configuracoes e o legado. Roda as migrations num schema proprio ate a
// V16, semeia veiculos no formato antigo (reservado so como status) e aplica a V17 por cima.
class MigracaoV17ReservasTest extends IntegracaoTest {

    private static final String SCHEMA = "migracao_v17";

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

    private void veiculo(String placa, String status) {
        jdbc.update("""
                INSERT INTO migracao_v17.veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, ?, ?)""", placa, status);
    }

    // Decisao do P.O.: o "reservado" sem dados de reserva volta para disponivel; os outros nao mudam.
    @Test
    void legado_reservadoSemReservaVoltaParaDisponivel_eNaoSobraReservadoSemReservaAtiva() {
        flyway("16").migrate();
        veiculo("LEG1A11", "reservado");
        veiculo("LEG2B22", "reservado");
        veiculo("DIS3C33", "disponivel");
        veiculo("VEN4D44", "vendido");

        flyway("17").migrate();

        Map<String, String> status = new java.util.HashMap<>();
        jdbc.query("SELECT placa, status FROM migracao_v17.veiculos",
                rs -> { status.put(rs.getString("placa"), rs.getString("status")); });
        assertThat(status).containsEntry("LEG1A11", "disponivel").containsEntry("LEG2B22", "disponivel")
                .containsEntry("DIS3C33", "disponivel").containsEntry("VEN4D44", "vendido");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM migracao_v17.veiculos v
                 WHERE v.status = 'reservado'
                   AND NOT EXISTS (SELECT 1 FROM migracao_v17.reservas r
                                    WHERE r.veiculo_id = v.id AND r.status = 'ativa')""", Integer.class)).isZero();
    }

    @Test
    void prazoDaReservaNasConfiguracoes_comecaEm7Dias() {
        flyway("17").migrate();

        assertThat(jdbc.queryForObject("SELECT prazo_reserva_dias FROM migracao_v17.configuracoes", Integer.class))
                .isEqualTo(7);
        assertThatThrownBy(() -> jdbc.update("UPDATE migracao_v17.configuracoes SET prazo_reserva_dias = 0"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // O banco segura as regras mesmo sem a API: sinal > 0, status da lista e uma ativa por veiculo.
    @Test
    void banco_exigeSinalPositivo_statusValido_eUmaAtivaPorVeiculo() {
        flyway("17").migrate();
        veiculo("RES1A11", "disponivel");
        jdbc.update("INSERT INTO migracao_v17.clientes (nome, cpf, telefone) VALUES ('Cliente', '52998224725', '34999990000')");
        jdbc.update("""
                INSERT INTO migracao_v17.funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES ('Vendedor', '11144477735', '34999990000', 'vendedor', 1.50, 'ativo', DATE '2025-01-01')""");
        String insert = """
                INSERT INTO migracao_v17.reservas (veiculo_id, cliente_id, vendedor_id, valor_sinal, valida_ate, status)
                SELECT v.id, c.id, f.id, ?::numeric, CURRENT_DATE + 7, ?
                  FROM migracao_v17.veiculos v, migracao_v17.clientes c, migracao_v17.funcionarios f""";

        assertThatThrownBy(() -> jdbc.update(insert, "0", "ativa")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(insert, "100.00", "pendente"))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update(insert, "100.00", "ativa");
        assertThatThrownBy(() -> jdbc.update(insert, "100.00", "ativa"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // Historico nao entra no indice: canceladas e expiradas convivem com a ativa.
        jdbc.update(insert, "100.00", "cancelada");
        jdbc.update(insert, "100.00", "expirada");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM migracao_v17.reservas", Integer.class)).isEqualTo(3);
    }
}
