package br.com.autosystem.consorcio;

import java.math.BigDecimal;

import static br.com.autosystem.commons.Dinheiro.dinheiro;

// Contas dos lances que dependem do grupo, em BigDecimal (2 casas, HALF_UP no resultado):
//   - lance fixo: percentual da carta definido pelo grupo, dentro da faixa das Configuracoes; o valor
//     nao e escolhido pelo cliente;
//   - lance embutido: sai da propria carta, ate o teto (grupo e Configuracoes), e por isso reduz o credito que
//     sobra para comprar o veiculo.
final class LanceConsorcio {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private LanceConsorcio() {
    }

    // O percentual do grupo vale, mas fica preso a faixa das Configuracoes (decisao do P.O.: 20% a 30%).
    static BigDecimal fixo(BigDecimal carta, BigDecimal percentualDoGrupo, BigDecimal faixaMinima,
                           BigDecimal faixaMaxima) {
        return percentual(carta, percentualFixo(percentualDoGrupo, faixaMinima, faixaMaxima));
    }

    // Lance fixo com o percentual escolhido na tela: o valor e da carta, e o percentual precisa estar na faixa.
    static BigDecimal fixoInformado(BigDecimal carta, BigDecimal percentualInformado) {
        return percentual(carta, percentualInformado);
    }

    static BigDecimal percentualFixo(BigDecimal percentualDoGrupo, BigDecimal faixaMinima, BigDecimal faixaMaxima) {
        return percentualDoGrupo.max(faixaMinima).min(faixaMaxima);
    }

    // O menor entre o teto do grupo e o das Configuracoes.
    static BigDecimal percentualMaximoEmbutido(BigDecimal tetoDoGrupo, BigDecimal tetoDasConfiguracoes) {
        return tetoDoGrupo.min(tetoDasConfiguracoes);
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
