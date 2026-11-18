package br.com.autosystem.commons;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

// Desconto na 1a parcela de financiamento e de consorcio (card das instituicoes parceiras): percentual
// gravado no contrato ou cota, custeado pela loja e dado so quando a parcela e paga ate o vencimento.
public final class DescontoPrimeiraParcela {

    private static final BigDecimal CEM = new BigDecimal("100");

    private DescontoPrimeiraParcela() {
    }

    // Valor do desconto em R$ (2 casas): parcela × percentual.
    public static BigDecimal valor(BigDecimal parcela, BigDecimal percentual) {
        return parcela.multiply(percentual).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    // Quanto o cliente paga na 1a parcela se pagar ate o vencimento.
    public static BigDecimal parcelaComDesconto(BigDecimal parcela, BigDecimal percentual) {
        return parcela.subtract(valor(parcela, percentual));
    }

    // Desconto dado na confirmacao: o do contrato se pagou ate o vencimento (inclusive), senao zero.
    public static BigDecimal naConfirmacao(BigDecimal parcela, BigDecimal percentual, LocalDate vencimento,
                                           LocalDate pagamento) {
        return pagamento.isAfter(vencimento) ? BigDecimal.ZERO.setScale(2) : valor(parcela, percentual);
    }
}
