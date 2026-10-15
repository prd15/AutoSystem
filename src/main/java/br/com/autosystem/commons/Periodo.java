package br.com.autosystem.commons;

import br.com.autosystem.commons.exception.ValidacaoException;

import java.time.LocalDate;

// Filtro de periodo das listagens: de/ate opcionais e inclusivos, sem limite do lado que faltar.
// Data inicial depois da final nao e um periodo vazio: e engano de quem filtrou, e a lista vazia
// passaria por "nao houve movimento".
public final class Periodo {

    private Periodo() {
    }

    public static void exigirValido(LocalDate de, LocalDate ate) {
        if (de != null && ate != null && de.isAfter(ate)) {
            throw ValidacaoException.deFiltro("ate", "A data final não pode ser anterior à data inicial.");
        }
    }
}
