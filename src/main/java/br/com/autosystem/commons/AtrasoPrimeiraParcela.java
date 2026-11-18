package br.com.autosystem.commons;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

// 1a parcela de financiamento ou consorcio vencida e ainda nao confirmada (card das instituicoes parceiras).
public final class AtrasoPrimeiraParcela {

    private AtrasoPrimeiraParcela() {
    }

    // Dias de atraso: so conta enquanto o contrato ou a cota aguarda a 1a parcela e o vencimento ja passou
    // (no proprio dia do vencimento ainda nao ha atraso). Zero nos demais casos.
    public static long dias(boolean aguardandoPrimeiraParcela, LocalDate vencimento, LocalDate hoje) {
        if (!aguardandoPrimeiraParcela || vencimento == null || !hoje.isAfter(vencimento)) {
            return 0;
        }
        return ChronoUnit.DAYS.between(vencimento, hoje);
    }
}
