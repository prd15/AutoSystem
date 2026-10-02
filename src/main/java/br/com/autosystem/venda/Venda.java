package br.com.autosystem.venda;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.consorcio.Consorcio;
import br.com.autosystem.financiamento.Financiamento;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.veiculo.Veiculo;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

// Venda e append-only nesta entrega (so criado_em, sem atualizado_em) -> nao estende BaseEntity.
// Relacoes (padrao do professor: o lado "muitos"/filho carrega a FK):
//   - @ManyToOne Cliente  (1 cliente realiza N vendas)
//   - @OneToOne  Veiculo  (1 venda registra 1 veiculo; veiculo em no maximo 1 venda -> FK UNIQUE)
//   - @ManyToOne Funcionario vendedor (guardado so por id; a API devolve o nome)
//   - @OneToOne  Financiamento / Consorcio usado no pagamento (opcionais; cada um paga 1 venda)
@Entity
@Table(name = "vendas")
@EntityListeners(AuditingEntityListener.class)
public class Venda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "veiculo_id", nullable = false)
    private Veiculo veiculo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    // Vendedor por id (V11): nome se repete entre homonimos e muda quando o funcionario e renomeado.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendedor_id", nullable = false)
    private Funcionario vendedor;

    @Column(name = "valor_venda", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorVenda;

    @Column(name = "data_venda", nullable = false)
    private LocalDate dataVenda;

    @Convert(converter = FormaPagamentoVendaConverter.class)
    @Column(name = "forma_pagamento", nullable = false, length = 13)
    private FormaPagamentoVenda formaPagamento;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "financiamento_id")
    private Financiamento financiamento;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consorcio_id")
    private Consorcio consorcio;

    @CreatedDate
    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Veiculo getVeiculo() {
        return veiculo;
    }

    public void setVeiculo(Veiculo veiculo) {
        this.veiculo = veiculo;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public Funcionario getVendedor() {
        return vendedor;
    }

    public void setVendedor(Funcionario vendedor) {
        this.vendedor = vendedor;
    }

    public BigDecimal getValorVenda() {
        return valorVenda;
    }

    public void setValorVenda(BigDecimal valorVenda) {
        this.valorVenda = valorVenda;
    }

    public LocalDate getDataVenda() {
        return dataVenda;
    }

    public void setDataVenda(LocalDate dataVenda) {
        this.dataVenda = dataVenda;
    }

    public FormaPagamentoVenda getFormaPagamento() {
        return formaPagamento;
    }

    public void setFormaPagamento(FormaPagamentoVenda formaPagamento) {
        this.formaPagamento = formaPagamento;
    }

    public Financiamento getFinanciamento() {
        return financiamento;
    }

    public void setFinanciamento(Financiamento financiamento) {
        this.financiamento = financiamento;
    }

    public Consorcio getConsorcio() {
        return consorcio;
    }

    public void setConsorcio(Consorcio consorcio) {
        this.consorcio = consorcio;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
