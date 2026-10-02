package br.com.autosystem.indicador.dto;

import br.com.autosystem.commons.RotuloMes;

import java.math.BigDecimal;

// Um ponto da serie mensal (meses sem venda aparecem com zero). 'rotulo' e o eixo do grafico
// da visao geral ("set"), derivado de 'mes' ("2026-09").
public record FaturamentoMensal(
        String mes,
        String rotulo,
        BigDecimal faturamento,
        long vendas
) {

    public FaturamentoMensal(String mes, BigDecimal faturamento, long vendas) {
        this(mes, RotuloMes.de(mes), faturamento, vendas);
    }
}
