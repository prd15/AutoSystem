package br.com.autosystem.commons;

import java.math.BigDecimal;
import java.math.RoundingMode;

// Regra unica de arredondamento de dinheiro: 2 casas, HALF_UP (o Math.round do front). Usada por
// venda, financiamento e consorcio para o que grava, valida e devolve baterem entre si.
public final class Dinheiro {

    private Dinheiro() {
    }

    public static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
