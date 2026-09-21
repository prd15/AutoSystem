package br.com.autosystem.veiculo;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

// O seed de dev precisa preencher versao/combustivel/cambio (V3) em todos os veiculos: sem isso a
// tela de Estoque mostra "Nao informada" em tudo e o QA nao tem o que testar sem cadastrar na mao.
class SeedVeiculoAtributosDevTest extends IntegracaoTest {

    @BeforeEach
    void aplicarSeedDeDesenvolvimento() throws IOException {
        jdbc.execute(new ClassPathResource("db/dev/afterMigrate.sql")
                .getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void todosOsVeiculosDoSeedTemVersaoCombustivelECambio() {
        Integer semAtributos = jdbc.queryForObject("""
                SELECT count(*) FROM veiculos
                 WHERE versao IS NULL OR combustivel IS NULL OR cambio IS NULL""", Integer.class);

        assertThat(semAtributos).isZero();
    }

    // O CHECK da V3 ja barra valor fora da lista; isto garante que o seed usa os valores do
    // contrato (minusculos), e nao rotulos de tela como "Automatico" ou "Flex".
    @Test
    void combustivelECambioUsamOsValoresDoContrato() {
        Integer fora = jdbc.queryForObject("""
                SELECT count(*) FROM veiculos
                 WHERE combustivel NOT IN ('gasolina','etanol','flex','diesel','hibrido','eletrico')
                    OR cambio NOT IN ('manual','automatico','automatizado','cvt')""", Integer.class);

        assertThat(fora).isZero();
    }
}
