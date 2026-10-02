package br.com.autosystem.consorcio;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

// calcularPlanoConsorcio do front em BigDecimal: total = carta + carta×adm% + carta×fundo% +
// carta×seguro%; parcela = total / parcelas. Só o resultado é arredondado (2 casas, HALF_UP).
record PlanoConsorcio(BigDecimal valorTotalPlano, BigDecimal valorParcela) {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    static PlanoConsorcio calcular(BigDecimal carta, BigDecimal taxaAdministracao, BigDecimal fundoReserva,
                                   BigDecimal seguro, int parcelas) {
        BigDecimal total = carta
                .add(percentual(carta, taxaAdministracao))
                .add(percentual(carta, fundoReserva))
                .add(percentual(carta, seguro));
        BigDecimal parcela = parcelas > 0
                ? total.divide(BigDecimal.valueOf(parcelas), MathContext.DECIMAL128)
                : BigDecimal.ZERO;
        return new PlanoConsorcio(dinheiro(total), dinheiro(parcela));
    }

    private static BigDecimal percentual(BigDecimal valor, BigDecimal taxa) {
        return valor.multiply(taxa).divide(CEM); // dividir por 100 é exato
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
