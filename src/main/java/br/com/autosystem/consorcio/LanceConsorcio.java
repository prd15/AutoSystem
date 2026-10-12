package br.com.autosystem.consorcio;

import java.math.BigDecimal;

import static br.com.autosystem.commons.Dinheiro.dinheiro;

// Contas dos lances que dependem do grupo, em BigDecimal (2 casas, HALF_UP no resultado):
//   - lance fixo: percentual da carta definido pelo grupo; o valor nao e escolhido pelo cliente;
//   - lance embutido: sai da propria carta, ate o teto do grupo, e por isso reduz o credito que
//     sobra para comprar o veiculo.
final class LanceConsorcio {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private LanceConsorcio() {
    }

    static BigDecimal fixo(BigDecimal carta, BigDecimal percentualDoGrupo) {
        return percentual(carta, percentualDoGrupo);
    }

    static BigDecimal maximoEmbutido(BigDecimal carta, BigDecimal tetoDoGrupo) {
        return percentual(carta, tetoDoGrupo);
    }

    // Quanto da carta sobra para a compra: o lance embutido e descontado; os demais sao pagos por fora.
    static BigDecimal creditoLiquido(BigDecimal carta, TipoLance tipoLance, BigDecimal valorLance) {
        return tipoLance == TipoLance.EMBUTIDO && valorLance != null ? carta.subtract(valorLance) : carta;
    }

    private static BigDecimal percentual(BigDecimal valor, BigDecimal taxa) {
        return dinheiro(valor.multiply(taxa).divide(CEM)); // dividir por 100 é exato
    }
}
