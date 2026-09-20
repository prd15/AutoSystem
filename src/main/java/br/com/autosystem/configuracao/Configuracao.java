package br.com.autosystem.configuracao;

import br.com.autosystem.commons.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

// Registro unico de configuracao da concessionaria (dados cadastrais + parametros
// comerciais/financeiros). Percentuais em % (1.50 = 1,5 %).
@Entity
@Table(name = "configuracoes")
public class Configuracao extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 18)
    private String cnpj;

    @Column(length = 20)
    private String telefone;

    @Column(length = 100)
    private String email;

    @Column(length = 80)
    private String cidade;

    @Column(length = 2)
    private String uf;

    @Column(name = "comissao_padrao", nullable = false, precision = 5, scale = 2)
    private BigDecimal comissaoPadrao;

    @Column(name = "limite_desconto", nullable = false, precision = 5, scale = 2)
    private BigDecimal limiteDesconto;

    @Column(name = "dia_pagamento_comissao", nullable = false)
    private Integer diaPagamentoComissao;

    @Column(name = "prazo_primeira_parcela", nullable = false)
    private Integer prazoPrimeiraParcela;

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getCnpj() {
        return cnpj;
    }

    public void setCnpj(String cnpj) {
        this.cnpj = cnpj;
    }

    public String getTelefone() {
        return telefone;
    }

    public void setTelefone(String telefone) {
        this.telefone = telefone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getCidade() {
        return cidade;
    }

    public void setCidade(String cidade) {
        this.cidade = cidade;
    }

    public String getUf() {
        return uf;
    }

    public void setUf(String uf) {
        this.uf = uf;
    }

    public BigDecimal getComissaoPadrao() {
        return comissaoPadrao;
    }

    public void setComissaoPadrao(BigDecimal comissaoPadrao) {
        this.comissaoPadrao = comissaoPadrao;
    }

    public BigDecimal getLimiteDesconto() {
        return limiteDesconto;
    }

    public void setLimiteDesconto(BigDecimal limiteDesconto) {
        this.limiteDesconto = limiteDesconto;
    }

    public Integer getDiaPagamentoComissao() {
        return diaPagamentoComissao;
    }

    public void setDiaPagamentoComissao(Integer diaPagamentoComissao) {
        this.diaPagamentoComissao = diaPagamentoComissao;
    }

    public Integer getPrazoPrimeiraParcela() {
        return prazoPrimeiraParcela;
    }

    public void setPrazoPrimeiraParcela(Integer prazoPrimeiraParcela) {
        this.prazoPrimeiraParcela = prazoPrimeiraParcela;
    }
}
