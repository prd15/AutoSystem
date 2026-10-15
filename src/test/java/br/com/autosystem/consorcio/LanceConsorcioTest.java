package br.com.autosystem.consorcio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class LanceConsorcioTest {

    private static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    @Test
    void lanceFixo_ehOPercentualDoGrupoSobreACarta() {
        assertThat(LanceConsorcio.fixo(bd("120000.00"), bd("25.00"), bd("1.00"), bd("100.00"))).isEqualByComparingTo("30000.00");
        assertThat(LanceConsorcio.fixo(bd("80000.00"), bd("20.00"), bd("1.00"), bd("100.00"))).isEqualByComparingTo("16000.00");
    }

    @Test
    void lanceFixo_arredondaParaDuasCasas() {
        // 99.999,99 × 25% = 24.999,9975
        assertThat(LanceConsorcio.fixo(bd("99999.99"), bd("25.00"), bd("1.00"), bd("100.00"))).isEqualTo(bd("25000.00"));
        // 1.000,10 × 12,5% = 125,0125
        assertThat(LanceConsorcio.fixo(bd("1000.10"), bd("12.50"), bd("1.00"), bd("100.00"))).isEqualTo(bd("125.01"));
    }

    // Decisao do P.O.: faixa de 20% a 30% sobre a carta, nas Configuracoes. O percentual do grupo vale
    // dentro da faixa; fora dela, a faixa limita.
    @Test
    void lanceFixo_ficaPresoAFaixaDasConfiguracoes() {
        BigDecimal carta = bd("100000.00");

        assertThat(LanceConsorcio.fixo(carta, bd("25.00"), bd("20.00"), bd("30.00"))).isEqualByComparingTo("25000.00");
        assertThat(LanceConsorcio.fixo(carta, bd("10.00"), bd("20.00"), bd("30.00"))).isEqualByComparingTo("20000.00");
        assertThat(LanceConsorcio.fixo(carta, bd("45.00"), bd("20.00"), bd("30.00"))).isEqualByComparingTo("30000.00");
    }

    @Test
    void tetoDoEmbutido_eOMenorEntreOGrupoEAsConfiguracoes() {
        assertThat(LanceConsorcio.percentualMaximoEmbutido(bd("30.00"), bd("25.00"))).isEqualByComparingTo("25.00");
        assertThat(LanceConsorcio.percentualMaximoEmbutido(bd("20.00"), bd("30.00"))).isEqualByComparingTo("20.00");
    }

    @Test
    void tetoDoEmbutido_ehOPercentualMaximoDoGrupoSobreACarta() {
        assertThat(LanceConsorcio.maximoEmbutido(bd("120000.00"), bd("30.00"))).isEqualByComparingTo("36000.00");
        assertThat(LanceConsorcio.maximoEmbutido(bd("150000.00"), bd("25.00"))).isEqualByComparingTo("37500.00");
    }

    @Test
    void creditoLiquido_descontaSoOLanceEmbutido() {
        BigDecimal carta = bd("120000.00");

        assertThat(LanceConsorcio.creditoLiquido(carta, TipoLance.EMBUTIDO, bd("30000.00")))
                .isEqualByComparingTo("90000.00");
        // Lance livre e fixo sao pagos por fora da carta: o credito continua inteiro.
        assertThat(LanceConsorcio.creditoLiquido(carta, TipoLance.LIVRE, bd("30000.00"))).isEqualByComparingTo(carta);
        assertThat(LanceConsorcio.creditoLiquido(carta, TipoLance.FIXO, bd("30000.00"))).isEqualByComparingTo(carta);
        assertThat(LanceConsorcio.creditoLiquido(carta, TipoLance.SEM_LANCE, null)).isEqualByComparingTo(carta);
    }

    @Test
    void lanceFixoInformado_ehOPercentualEscolhidoSobreACarta() {
        assertThat(LanceConsorcio.fixoInformado(bd("120000.00"), bd("22.50"))).isEqualByComparingTo("27000.00");
        assertThat(LanceConsorcio.fixoInformado(bd("99999.99"), bd("30.00"))).isEqualByComparingTo("30000.00");
    }
}
