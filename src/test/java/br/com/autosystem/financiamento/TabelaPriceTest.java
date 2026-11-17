package br.com.autosystem.financiamento;

import br.com.autosystem.financiamento.dto.SimulacaoResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
                48, new BigDecimal("0.0189"), BigDecimal.ZERO);
        double parcela = parcelaDoFront(84500, 0.0189, 48);

        assertThat(sim.financiado()).isEqualByComparingTo("84500.00");
        assertThat(sim.parcela()).isEqualByComparingTo(centavos(parcela));
        // Total e juros pela parcela já arredondada, como o contrato grava (QA #53).
        assertThat(sim.total()).isEqualByComparingTo(centavos(parcela).multiply(BigDecimal.valueOf(48)));
        assertThat(sim.juros()).isEqualByComparingTo(sim.total().subtract(new BigDecimal("84500.00")));
        assertThat(sim.cetAnual().doubleValue()).isCloseTo(Math.pow(1.0189, 12) - 1, within(0.000001));

        assertThat(sim.tabela()).hasSize(48);
        SimulacaoResponse.Linha primeira = sim.tabela().get(0);
        assertThat(primeira.n()).isEqualTo(1);
        assertThat(primeira.juros()).isEqualByComparingTo(centavos(84500 * 0.0189));
        assertThat(primeira.amortizacao()).isEqualByComparingTo(centavos(parcela - 84500 * 0.0189));
        // A última parcela zera o saldo (nunca fica negativo).
        assertThat(sim.tabela().get(47).saldo()).isEqualByComparingTo("0.00");
    }

    // QA #53: simulação e contrato com os mesmos valores tinham total diferente em R$ 0,04
    // (simulação 85.294,84; contrato 85.294,80). Agora os dois usam a parcela arredondada × n.
    @Test
    void simular_casoDoQa_totalIgualAoDoContrato() {
        SimulacaoResponse sim = TabelaPrice.simular(new BigDecimal("100000.00"), new BigDecimal("20000.00"),
                12, new BigDecimal("0.01"), BigDecimal.ZERO);

        assertThat(sim.parcela()).isEqualByComparingTo("7107.90");
        assertThat(sim.total()).isEqualByComparingTo("85294.80");
        assertThat(sim.juros()).isEqualByComparingTo("5294.80");
    }

    @ParameterizedTest
    @CsvSource({
            "100000.00, 20000.00, 12, 0.01",
            "109500.00, 25000.00, 48, 0.0189",
            "150000.00, 30000.00, 72, 0.0215",
            "90000.00, 10000.00, 72, 0.0099",
            "100000.00, 0.00, 48, 0",
            "50000.00, 5000.00, 12, 0"
    })
    void simular_parcelaETotalBatemComOContrato(String valor, String entrada, int n, String taxa) {
        BigDecimal financiado = new BigDecimal(valor).subtract(new BigDecimal(entrada));
        BigDecimal i = new BigDecimal(taxa);
        BigDecimal parcelaContrato = TabelaPrice.parcelaDoContrato(financiado, i, n);
        BigDecimal totalContrato = TabelaPrice.totalDoContrato(parcelaContrato, n);

        SimulacaoResponse sim = TabelaPrice.simular(new BigDecimal(valor), new BigDecimal(entrada), n, i, BigDecimal.ZERO);

        assertThat(sim.parcela()).isEqualByComparingTo(parcelaContrato);
        assertThat(sim.total()).isEqualByComparingTo(totalContrato);
        assertThat(sim.juros()).isEqualByComparingTo(totalContrato.subtract(financiado).max(BigDecimal.ZERO));
        assertThat(sim.tabela()).hasSize(n);
        assertThat(sim.tabela()).allSatisfy(linha -> assertThat(linha.parcela()).isEqualByComparingTo(parcelaContrato));
        assertThat(sim.tabela().get(n - 1).saldo()).isEqualByComparingTo("0.00");
    }

    @Test
    void simular_taxaZero_arredondamentoNaoGeraJurosNegativos() {
        // 100.000 / 48 = 2.083,33 -> total 99.999,84 (o mesmo que o contrato grava); juros ficam 0.
        SimulacaoResponse sim = TabelaPrice.simular(new BigDecimal("100000.00"), BigDecimal.ZERO, 48, BigDecimal.ZERO, BigDecimal.ZERO);

        assertThat(sim.parcela()).isEqualByComparingTo("2083.33");
        assertThat(sim.total()).isEqualByComparingTo("99999.84");
        assertThat(sim.juros()).isEqualByComparingTo("0.00");
    }

    // Card das instituicoes parceiras: a simulacao devolve tambem a 1a parcela com o desconto (5% de 7.107,90 =
    // 355,395 -> 355,40; a 1a parcela sai por 6.752,50).
    @Test
    void simular_devolveAPrimeiraParcelaComODesconto() {
        SimulacaoResponse sim = TabelaPrice.simular(new BigDecimal("100000.00"), new BigDecimal("20000.00"),
                12, new BigDecimal("0.01"), new BigDecimal("5.00"));

        assertThat(sim.descontoPrimeiraParcela()).isEqualByComparingTo("5.00");
        assertThat(sim.primeiraParcelaComDesconto()).isEqualByComparingTo("6752.50");
        assertThat(sim.parcela()).isEqualByComparingTo("7107.90");
    }
}
