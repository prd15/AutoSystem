package br.com.autosystem.reserva;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Seed de dev depois da V17: os dois carros que o front mostra como reservados tem reserva de verdade
// (cliente, vendedor, sinal, validade) e nao sobra veiculo reservado sem reserva ativa.
class SeedReservasDevTest extends IntegracaoTest {

    private String seed;

    @BeforeEach
    void aplicarSeedDeDesenvolvimento() throws IOException {
        seed = new ClassPathResource("db/dev/afterMigrate.sql").getContentAsString(StandardCharsets.UTF_8);
        jdbc.execute(seed);
    }

    @Test
    void osDoisReservadosDoSeedTemReservaAtivaDentroDoPrazo() {
        List<String> placas = jdbc.queryForList("""
                SELECT v.placa FROM reservas r JOIN veiculos v ON v.id = r.veiculo_id
                 WHERE r.status = 'ativa' AND v.status = 'reservado'
                   AND r.valor_sinal > 0 AND r.valida_ate BETWEEN CURRENT_DATE AND CURRENT_DATE + 7
                 ORDER BY v.placa""", String.class);

        assertThat(placas).containsExactly("PQT7C09", "QWE5L31");
    }

    @Test
    void naoSobraVeiculoReservadoSemReservaAtiva() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM veiculos v
                 WHERE v.status = 'reservado'
                   AND NOT EXISTS (SELECT 1 FROM reservas r WHERE r.veiculo_id = v.id AND r.status = 'ativa')""",
                Integer.class)).isZero();
    }

    // Idempotente como o resto do seed: rodar de novo (cada subida do perfil dev) nao duplica.
    @Test
    void rodarDeNovo_naoDuplicaAsReservas() {
        jdbc.execute(seed);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM reservas", Integer.class)).isEqualTo(2);
    }
}
