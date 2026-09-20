package br.com.autosystem.configuracao.dto;

import br.com.autosystem.configuracao.Configuracao;

import java.math.BigDecimal;

// Saida em snake_case (config global): comissao_padrao, limite_desconto, dia_pagamento_comissao...
// Agrupada como o front consome (configuracoes-page.tsx): concessionaria / comercial / financeiro.
public record ConfiguracaoResponse(
        Concessionaria concessionaria,
        Comercial comercial,
        Financeiro financeiro
) {

    public record Concessionaria(String nome, String cnpj, String telefone, String email,
                                 String cidade, String uf) {
    }

    public record Comercial(BigDecimal comissaoPadrao, BigDecimal limiteDesconto) {
    }

    public record Financeiro(Integer diaPagamentoComissao, Integer prazoPrimeiraParcela) {
    }

    public static ConfiguracaoResponse from(Configuracao c) {
        return new ConfiguracaoResponse(
                new Concessionaria(c.getNome(), c.getCnpj(), c.getTelefone(), c.getEmail(),
                        c.getCidade(), c.getUf()),
                new Comercial(c.getComissaoPadrao(), c.getLimiteDesconto()),
                new Financeiro(c.getDiaPagamentoComissao(), c.getPrazoPrimeiraParcela()));
    }
}
