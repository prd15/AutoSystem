package br.com.autosystem.configuracao;

import br.com.autosystem.configuracao.ConfiguracaoService.Limites;

import java.math.BigDecimal;

// Limites iniciais da decisao do P.O. (V13), para os testes de unidade que simulam o ConfiguracaoService.
public final class LimitesDeTeste {

    public static final Limites PADRAO = new Limites(new BigDecimal("10.00"), 30, new BigDecimal("20.00"), 30,
            new BigDecimal("20.00"), new BigDecimal("30.00"), new BigDecimal("30.00"));

    private LimitesDeTeste() {
    }
}
