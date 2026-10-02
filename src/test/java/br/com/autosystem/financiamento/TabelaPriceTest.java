package br.com.autosystem.financiamento;

import br.com.autosystem.financiamento.dto.SimulacaoResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

// Contas da Tabela Price. O "oráculo" é a mesma fórmula do front (store.parcelaPrice / lib#simular)
// em double, arredondada como o front arredonda: o back tem de dar o mesmo centavo.
class TabelaPriceTest {

    private static double parcelaDoFront(double principal, double taxa, int n) {
        if (taxa == 0) {
            return principal / n;
        }
        return (principal * taxa) / (1 - Math.pow(1 + taxa, -n));
    }

    private static BigDecimal centavos(double valor) {
        return BigDecimal.valueOf(Math.round(valor * 100) / 100.0);
    }

    @Test
    void parcelaDoContrato_bateComOFront_noCentavo() {
        // Contratos do seed do front: Nivus (84.500 a 1,89% em 48x), Kicks e HB20.
        assertThat(TabelaPrice.parcelaDoContrato(new BigDecimal("84500.00"), new BigDecimal("0.0189"), 48))
                .isEqualByComparingTo(centavos(parcelaDoFront(84500, 0.0189, 48)));
        assertThat(TabelaPrice.parcelaDoContrato(new BigDecimal("71900.00"), new BigDecimal("0.0175"), 36))
                .isEqualByComparingTo(centavos(parcelaDoFront(71900, 0.0175, 36)));
        assertThat(TabelaPrice.parcelaDoContrato(new BigDecimal("40000.00"), new BigDecimal("0.0210"), 24))
                .isEqualByComparingTo(centavos(parcelaDoFront(40000, 0.021, 24)));
    }

    @Test
    void taxaZero_parcelaEhPrincipalDivididoPeloNumeroDeParcelas() {
        assertThat(TabelaPrice.parcelaDoContrato(new BigDecimal("100000.00"), BigDecimal.ZERO, 48))
                .isEqualByComparingTo("2083.33");
    }

    @Test
    void totalDoContrato_ehAParcelaArredondadaVezesN() {
        BigDecimal parcela = TabelaPrice.parcelaDoContrato(new BigDecimal("84500.00"), new BigDecimal("0.0189"), 48);
        assertThat(TabelaPrice.totalDoContrato(parcela, 48))
                .isEqualByComparingTo(parcela.multiply(BigDecimal.valueOf(48)));
    }

    @Test
    void simular_reproduzOSimuladorDoFront() {
        SimulacaoResponse sim = TabelaPrice.simular(new BigDecimal("109500.00"), new BigDecimal("25000.00"),
                48, new BigDecimal("0.0189"));
        double parcela = parcelaDoFront(84500, 0.0189, 48);

        assertThat(sim.financiado()).isEqualByComparingTo("84500.00");
        assertThat(sim.parcela()).isEqualByComparingTo(centavos(parcela));
        assertThat(sim.total()).isEqualByComparingTo(centavos(parcela * 48));
        assertThat(sim.juros()).isEqualByComparingTo(centavos(parcela * 48 - 84500));
        assertThat(sim.cetAnual().doubleValue()).isCloseTo(Math.pow(1.0189, 12) - 1, within(0.000001));

        assertThat(sim.tabela()).hasSize(48);
        SimulacaoResponse.Linha primeira = sim.tabela().get(0);
        assertThat(primeira.n()).isEqualTo(1);
        assertThat(primeira.juros()).isEqualByComparingTo(centavos(84500 * 0.0189));
        assertThat(primeira.amortizacao()).isEqualByComparingTo(centavos(parcela - 84500 * 0.0189));
        // A última parcela zera o saldo (nunca fica negativo).
        assertThat(sim.tabela().get(47).saldo()).isEqualByComparingTo("0.00");
    }
}
