package br.com.autosystem.commons.security;

import br.com.autosystem.commons.exception.MuitasTentativasException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class TentativasDeLoginTest {

    // Relogio que o teste adianta a mao.
    private static final class Relogio extends Clock {
        private Instant agora = Instant.parse("2026-10-14T12:00:00Z");

        void avancar(Duration tempo) {
            agora = agora.plus(tempo);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("America/Sao_Paulo");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    private final Relogio relogio = new Relogio();
    private final TentativasDeLogin tentativas =
            new TentativasDeLogin(5, Duration.ofMinutes(15), Duration.ofMinutes(15), relogio);

    private void falhar(String email, int vezes) {
        for (int i = 0; i < vezes; i++) {
            tentativas.registrarFalha(email);
        }
    }

    @Test
    void quatroFalhas_aindaLiberado() {
        falhar("ana@x.com", 4);

        assertThatCode(() -> tentativas.exigirLiberado("ana@x.com")).doesNotThrowAnyException();
    }

    @Test
    void quintaFalha_bloqueiaPorQuinzeMinutos_comOTempoQueFalta() {
        falhar("ana@x.com", 5);

        MuitasTentativasException ex = catchThrowableOfType(
                () -> tentativas.exigirLiberado("ana@x.com"), MuitasTentativasException.class);
        assertThat(ex.getEspera()).isEqualTo(Duration.ofMinutes(15));
        assertThat(ex.getMessage()).isEqualTo("Muitas tentativas de login sem sucesso. Tente novamente em 15 minutos.");

        relogio.avancar(Duration.ofMinutes(14).plusSeconds(30));
        ex = catchThrowableOfType(() -> tentativas.exigirLiberado("ana@x.com"), MuitasTentativasException.class);
        assertThat(ex.getMessage()).endsWith("em 1 minuto.");
    }

    @Test
    void passadoOBloqueio_liberaEZeraAContagem() {
        falhar("ana@x.com", 5);
        relogio.avancar(Duration.ofMinutes(15));

        assertThatCode(() -> tentativas.exigirLiberado("ana@x.com")).doesNotThrowAnyException();
        falhar("ana@x.com", 4);
        assertThatCode(() -> tentativas.exigirLiberado("ana@x.com")).doesNotThrowAnyException();
    }

    @Test
    void loginCerto_zeraAsFalhas() {
        falhar("ana@x.com", 4);
        tentativas.registrarSucesso("ana@x.com");
        falhar("ana@x.com", 4);

        assertThatCode(() -> tentativas.exigirLiberado("ana@x.com")).doesNotThrowAnyException();
    }

    // Falhas espalhadas: so contam as que cabem na janela de 15 minutos a partir da primeira.
    @Test
    void falhasForaDaJanela_naoSeSomam() {
        falhar("ana@x.com", 4);
        relogio.avancar(Duration.ofMinutes(16));
        falhar("ana@x.com", 4);

        assertThatCode(() -> tentativas.exigirLiberado("ana@x.com")).doesNotThrowAnyException();
    }

    @Test
    void cadaEmailTemASuaContagem() {
        falhar("ana@x.com", 5);

        assertThatCode(() -> tentativas.exigirLiberado("bia@x.com")).doesNotThrowAnyException();
    }
}
