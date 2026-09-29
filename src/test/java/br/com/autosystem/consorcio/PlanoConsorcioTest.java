package br.com.autosystem.consorcio;

import br.com.autosystem.commons.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Cálculo do plano (calcularPlanoConsorcio do front) e sorteio do número da cota (gerarNumeroCota).
class PlanoConsorcioTest {

    @Test
    void plano_reproduzACotaDoSeedDoFront() {
        // Carta de 120 mil a 17% + 2% + 0% em 80x -> 142.800,00 e 1.785,00 (valores do store.ts).
        PlanoConsorcio plano = PlanoConsorcio.calcular(new BigDecimal("120000.00"), new BigDecimal("17.00"),
                new BigDecimal("2.00"), BigDecimal.ZERO, 80);

        assertThat(plano.valorTotalPlano()).isEqualByComparingTo("142800.00");
        assertThat(plano.valorParcela()).isEqualByComparingTo("1785.00");
    }

    @Test
    void plano_arredondaSoOResultado_parcelaSobreOTotalExato() {
        // 77.777,77 × 1,18 = 91.777,7686 -> total 91.777,77; parcela = 91.777,7686 / 36 = 2.549,38.
        PlanoConsorcio plano = PlanoConsorcio.calcular(new BigDecimal("77777.77"), new BigDecimal("16.00"),
                new BigDecimal("2.00"), BigDecimal.ZERO, 36);

        assertThat(plano.valorTotalPlano()).isEqualByComparingTo("91777.77");
        assertThat(plano.valorParcela()).isEqualByComparingTo("2549.38");
    }

    // Gerador que sempre "sorteia" o mesmo número (para forçar colisão).
    private static RandomGenerator sempre(int valor) {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                return valor;
            }

            @Override
            public int nextInt(int origem, int limite) {
                return valor;
            }
        };
    }

    @Test
    void numeroCota_sorteadoLivre_ehUsado() {
        assertThat(ConsorcioService.sortearNumeroCota(Set.of(10000), sempre(54321))).isEqualTo(54321);
    }

    @Test
    void numeroCota_seOSorteioSoCaiEmUsado_varreAFaixaEmOrdem() {
        assertThat(ConsorcioService.sortearNumeroCota(Set.of(54321, 10000, 10001), sempre(54321))).isEqualTo(10002);
    }

    @Test
    void numeroCota_semNumeroLivre_recusa() {
        Set<Integer> todos = new HashSet<>();
        IntStream.rangeClosed(10000, 99999).forEach(todos::add);

        assertThatThrownBy(() -> ConsorcioService.sortearNumeroCota(todos, sempre(12345)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Não há números de cota disponíveis.");
    }
}
