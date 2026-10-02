package br.com.autosystem.commons;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

// Rotulo dos graficos mensais: o mesmo texto que o front gerava no store.ts
// (toLocaleDateString pt-BR, month: "short", sem ponto).
class RotuloMesTest {

    @Test
    void de_devolveAbreviacaoPtBrMinusculaSemPonto_paraOsDozeMeses() {
        List<String> rotulos = IntStream.rangeClosed(1, 12)
                .mapToObj(m -> RotuloMes.de("2026-%02d".formatted(m)))
                .toList();

        assertThat(rotulos).containsExactly(
                "jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez");
    }
}
