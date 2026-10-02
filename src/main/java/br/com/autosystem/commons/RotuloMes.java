package br.com.autosystem.commons;

import java.time.Month;
import java.time.format.TextStyle;
import java.util.Locale;

// Rotulo curto do mes para os graficos ("2026-09" -> "set"): abreviacao pt-BR, minuscula e
// sem o ponto, igual ao toLocaleDateString do front. Usado nas series mensais de indicadores
// e do financeiro.
public final class RotuloMes {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private RotuloMes() {
    }

    // mes no formato "yyyy-MM".
    public static String de(String mes) {
        int numeroMes = Integer.parseInt(mes.substring(5, 7));
        String abrev = Month.of(numeroMes).getDisplayName(TextStyle.SHORT, PT_BR).replace(".", "");
        return abrev.toLowerCase(PT_BR);
    }
}
