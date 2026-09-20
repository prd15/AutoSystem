package br.com.autosystem.commons;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

// Fuso horario da aplicacao (America/Sao_Paulo). Fonte unica para converter os carimbos
// Instant das entidades em datas (yyyy-mm-dd) nas respostas. O Clock do app (card A8) usa o mesmo.
public final class Fuso {

    public static final ZoneId PADRAO = ZoneId.of("America/Sao_Paulo");

    private Fuso() {
    }

    // Instant -> LocalDate no fuso da aplicacao (null-safe: null continua null).
    public static LocalDate dataDe(Instant instant) {
        return instant == null ? null : LocalDate.ofInstant(instant, PADRAO);
    }
}
