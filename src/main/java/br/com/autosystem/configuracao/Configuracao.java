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

    @Column(name = "comissao_maxima", nullable = false, precision = 5, scale = 2)
    private BigDecimal comissaoMaxima;

    @Column(name = "venda_dias_retroativos", nullable = false)
    private Integer vendaDiasRetroativos;

    @Column(name = "venda_acrescimo_maximo", nullable = false, precision = 5, scale = 2)
    private BigDecimal vendaAcrescimoMaximo;

    @Column(name = "lance_fixo_minimo", nullable = false, precision = 5, scale = 2)
    private BigDecimal lanceFixoMinimo;

    @Column(name = "lance_fixo_maximo", nullable = false, precision = 5, scale = 2)
    private BigDecimal lanceFixoMaximo;

    @Column(name = "lance_embutido_maximo", nullable = false, precision = 5, scale = 2)
    private BigDecimal lanceEmbutidoMaximo;

    @Column(name = "prazo_reserva_dias", nullable = false)
    private Integer prazoReservaDias;

    @Column(name = "desconto_primeira_parcela_financiamento", nullable = false, precision = 5, scale = 2)
    private BigDecimal descontoPrimeiraParcelaFinanciamento;

    @Column(name = "desconto_primeira_parcela_consorcio", nullable = false, precision = 5, scale = 2)
    private BigDecimal descontoPrimeiraParcelaConsorcio;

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

    public BigDecimal getComissaoMaxima() {
        return comissaoMaxima;
    }

    public void setComissaoMaxima(BigDecimal comissaoMaxima) {
        this.comissaoMaxima = comissaoMaxima;
    }

    public Integer getVendaDiasRetroativos() {
        return vendaDiasRetroativos;
    }

    public void setVendaDiasRetroativos(Integer vendaDiasRetroativos) {
        this.vendaDiasRetroativos = vendaDiasRetroativos;
    }

    public BigDecimal getVendaAcrescimoMaximo() {
        return vendaAcrescimoMaximo;
    }

    public void setVendaAcrescimoMaximo(BigDecimal vendaAcrescimoMaximo) {
        this.vendaAcrescimoMaximo = vendaAcrescimoMaximo;
    }

    public BigDecimal getLanceFixoMinimo() {
        return lanceFixoMinimo;
    }

    public void setLanceFixoMinimo(BigDecimal lanceFixoMinimo) {
        this.lanceFixoMinimo = lanceFixoMinimo;
    }

    public BigDecimal getLanceFixoMaximo() {
        return lanceFixoMaximo;
    }

    public void setLanceFixoMaximo(BigDecimal lanceFixoMaximo) {
        this.lanceFixoMaximo = lanceFixoMaximo;
    }

    public BigDecimal getLanceEmbutidoMaximo() {
        return lanceEmbutidoMaximo;
    }

    public void setLanceEmbutidoMaximo(BigDecimal lanceEmbutidoMaximo) {
        this.lanceEmbutidoMaximo = lanceEmbutidoMaximo;
    }

    public Integer getPrazoReservaDias() {
        return prazoReservaDias;
    }

    public void setPrazoReservaDias(Integer prazoReservaDias) {
        this.prazoReservaDias = prazoReservaDias;
    }

    public BigDecimal getDescontoPrimeiraParcelaFinanciamento() {
        return descontoPrimeiraParcelaFinanciamento;
    }

    public void setDescontoPrimeiraParcelaFinanciamento(BigDecimal descontoPrimeiraParcelaFinanciamento) {
        this.descontoPrimeiraParcelaFinanciamento = descontoPrimeiraParcelaFinanciamento;
    }

    public BigDecimal getDescontoPrimeiraParcelaConsorcio() {
        return descontoPrimeiraParcelaConsorcio;
    }

    public void setDescontoPrimeiraParcelaConsorcio(BigDecimal descontoPrimeiraParcelaConsorcio) {
        this.descontoPrimeiraParcelaConsorcio = descontoPrimeiraParcelaConsorcio;
    }
}
