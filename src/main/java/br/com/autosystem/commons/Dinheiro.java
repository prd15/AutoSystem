package br.com.autosystem.commons;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

// Regra unica de arredondamento de dinheiro: 2 casas, HALF_UP (o Math.round do front). Usada por
// venda, financiamento e consorcio para o que grava, valida e devolve baterem entre si.
public final class Dinheiro {

    private Dinheiro() {
    }

    public static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    // Valor por extenso para mensagens ao usuario, no padrao brasileiro: "R$ 36.000,00".
    public static String emReais(BigDecimal valor) {
        DecimalFormat formato = new DecimalFormat("#,##0.00",
                DecimalFormatSymbols.getInstance(Locale.forLanguageTag("pt-BR")));
        return "R$ " + formato.format(dinheiro(valor));
    }
}
