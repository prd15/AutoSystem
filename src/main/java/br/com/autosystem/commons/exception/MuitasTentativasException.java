package br.com.autosystem.commons.exception;

import java.time.Duration;

// Login bloqueado por excesso de senhas erradas -> HTTP 429, com o tempo que falta no Retry-After.
public class MuitasTentativasException extends RuntimeException {

    private final Duration espera;

    public MuitasTentativasException(Duration espera) {
        super("Muitas tentativas de login sem sucesso. Tente novamente em " + minutos(espera) + ".");
        this.espera = espera;
    }

    public Duration getEspera() {
        return espera;
    }

    private static String minutos(Duration espera) {
        long minutos = Math.max(1, (espera.toSeconds() + 59) / 60);
        return minutos == 1 ? "1 minuto" : minutos + " minutos";
    }
}
