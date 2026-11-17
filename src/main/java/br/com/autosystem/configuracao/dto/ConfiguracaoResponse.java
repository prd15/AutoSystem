package br.com.autosystem.configuracao.dto;

import br.com.autosystem.configuracao.Configuracao;

import java.math.BigDecimal;

// Saida em snake_case (config global): comissao_padrao, limite_desconto, dia_pagamento_comissao...
// Agrupada como o front consome (configuracoes-page.tsx): concessionaria / comercial / financeiro.
public record ConfiguracaoResponse(
        Concessionaria concessionaria,
        Comercial comercial,
        Financeiro financeiro,
        Consorcio consorcio
) {

    public record Concessionaria(String nome, String cnpj, String telefone, String email,
                                 String cidade, String uf) {
    }

    // comissao_maxima: teto da comissao de qualquer vendedor; venda_dias_retroativos: quantos dias
    // atras a data da venda pode estar; venda_acrescimo_maximo: % acima do preco do veiculo;
    // prazo_reserva_dias: quantos dias uma reserva de veiculo vale (no maximo e por padrao).
    public record Comercial(BigDecimal comissaoPadrao, BigDecimal limiteDesconto, BigDecimal comissaoMaxima,
                            Integer vendaDiasRetroativos, BigDecimal vendaAcrescimoMaximo,
                            Integer prazoReservaDias) {
    }

    public record Financeiro(Integer diaPagamentoComissao, Integer prazoPrimeiraParcela) {
    }

    // Lances do consorcio, em % da carta: faixa do lance fixo e teto do embutido.
    public record Consorcio(BigDecimal lanceFixoMinimo, BigDecimal lanceFixoMaximo,
                            BigDecimal lanceEmbutidoMaximo) {
    }

    public static ConfiguracaoResponse from(Configuracao c) {
        return new ConfiguracaoResponse(
                new Concessionaria(c.getNome(), c.getCnpj(), c.getTelefone(), c.getEmail(),
                        c.getCidade(), c.getUf()),
                new Comercial(c.getComissaoPadrao(), c.getLimiteDesconto(), c.getComissaoMaxima(),
                        c.getVendaDiasRetroativos(), c.getVendaAcrescimoMaximo(), c.getPrazoReservaDias()),
                new Financeiro(c.getDiaPagamentoComissao(), c.getPrazoPrimeiraParcela()),
                new Consorcio(c.getLanceFixoMinimo(), c.getLanceFixoMaximo(), c.getLanceEmbutidoMaximo()));
    }
}
