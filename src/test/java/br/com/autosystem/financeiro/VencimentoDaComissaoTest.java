package br.com.autosystem.financeiro;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// Vencimento da comissao pelo dia de pagamento das Configuracoes.
class VencimentoDaComissaoTest {

    @ParameterizedTest(name = "venda {0}, dia {1} -> {2}")
    @CsvSource({
            // 31 = sempre o ultimo dia do mes da venda (padrao; a decisao do P.O. de 18/09/2026)
            "2026-10-14, 31, 2026-10-31",
            "2026-02-10, 31, 2026-02-28",
            "2028-02-10, 31, 2028-02-29",
            "2026-04-30, 31, 2026-04-30",
            // dia no mes da venda, se ainda nao passou (inclusive o proprio dia)
            "2026-10-14, 20, 2026-10-20",
            "2026-10-14, 14, 2026-10-14",
            // ja passou: mesmo dia do mes seguinte
            "2026-10-14, 10, 2026-11-10",
            "2026-12-20, 5, 2027-01-05",
            // mes mais curto que o dia: o ultimo dia do mes
            "2026-02-03, 30, 2026-02-28",
            "2026-01-31, 30, 2026-02-28"
    })
    void venceNoDiaConfigurado(LocalDate venda, int dia, LocalDate esperado) {
        assertThat(LancamentoService.vencimentoDaComissao(venda, dia)).isEqualTo(esperado);
    }
}
