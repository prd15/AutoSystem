package br.com.autosystem.financiamento;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.commons.BaseEntity;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.parceiro.Parceiro;
import br.com.autosystem.veiculo.Veiculo;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

// Contrato de financiamento (Tabela Price). Relacoes com o lado "muitos" dono da FK:
//   - @ManyToOne Cliente     (1 cliente contrata N financiamentos)
//   - @ManyToOne Veiculo     (N ao longo do tempo: contratos cancelados nao impedem um novo)
//   - @ManyToOne Funcionario (vendedor responsavel; opcional)
@Entity
@Table(name = "financiamentos")
public class Financiamento extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "veiculo_id", nullable = false)
    private Veiculo veiculo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendedor_id")
    private Funcionario vendedor;

    // Banco parceiro que financia (V18): quem paga o veiculo a loja e recebe as parcelas do cliente.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "banco_id", nullable = false)
    private Parceiro banco;

    @Column(name = "valor_veiculo", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorVeiculo;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal entrada;

    @Column(name = "valor_financiado", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorFinanciado;

    @Column(nullable = false)
    private int parcelas;

    // Fracao mensal: 0.018900 = 1,89% a.m.
    @Column(name = "taxa_mensal", nullable = false, precision = 7, scale = 6)
    private BigDecimal taxaMensal;

    @Column(name = "valor_parcela", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorParcela;

    @Column(name = "valor_total_financiamento", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorTotalFinanciamento;

    // Data da primeira parcela.
    @Column(nullable = false)
    private LocalDate inicio;

    @Convert(converter = StatusFinanciamentoConverter.class)
    @Column(nullable = false, length = 30)
    private StatusFinanciamento status = StatusFinanciamento.EM_ANALISE;

    // Dia em que o cliente pagou a 1a parcela (confirmado por admin ou gerente). Nulo antes disso e nos
    // contratos convertidos do historico (V18).
    @Column(name = "primeira_parcela_paga_em")
    private LocalDate primeiraParcelaPagaEm;

    // % de desconto na 1a parcela, das Configuracoes no dia da criacao (nao muda depois).
    @Column(name = "desconto_primeira_parcela", nullable = false, precision = 5, scale = 2)
    private BigDecimal descontoPrimeiraParcela = BigDecimal.ZERO;

    // Desconto em R$ dado na confirmacao (zero se pagou depois do vencimento); nulo antes de confirmar.
    @Column(name = "primeira_parcela_desconto", precision = 12, scale = 2)
    private BigDecimal primeiraParcelaDesconto;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public Veiculo getVeiculo() {
        return veiculo;
    }

    public void setVeiculo(Veiculo veiculo) {
        this.veiculo = veiculo;
    }

    public Funcionario getVendedor() {
        return vendedor;
    }

    public void setVendedor(Funcionario vendedor) {
        this.vendedor = vendedor;
    }

    public Parceiro getBanco() {
        return banco;
    }

    public void setBanco(Parceiro banco) {
        this.banco = banco;
    }

    public BigDecimal getValorVeiculo() {
        return valorVeiculo;
    }

    public void setValorVeiculo(BigDecimal valorVeiculo) {
        this.valorVeiculo = valorVeiculo;
    }

    public BigDecimal getEntrada() {
        return entrada;
    }

    public void setEntrada(BigDecimal entrada) {
        this.entrada = entrada;
    }

    public BigDecimal getValorFinanciado() {
        return valorFinanciado;
    }

    public void setValorFinanciado(BigDecimal valorFinanciado) {
        this.valorFinanciado = valorFinanciado;
    }

    public int getParcelas() {
        return parcelas;
    }

    public void setParcelas(int parcelas) {
        this.parcelas = parcelas;
    }

    public BigDecimal getTaxaMensal() {
        return taxaMensal;
    }

    public void setTaxaMensal(BigDecimal taxaMensal) {
        this.taxaMensal = taxaMensal;
    }

    public BigDecimal getValorParcela() {
        return valorParcela;
    }

    public void setValorParcela(BigDecimal valorParcela) {
        this.valorParcela = valorParcela;
    }

    public BigDecimal getValorTotalFinanciamento() {
        return valorTotalFinanciamento;
    }

    public void setValorTotalFinanciamento(BigDecimal valorTotalFinanciamento) {
        this.valorTotalFinanciamento = valorTotalFinanciamento;
    }

    public LocalDate getInicio() {
        return inicio;
    }

    public void setInicio(LocalDate inicio) {
        this.inicio = inicio;
    }

    public BigDecimal getDescontoPrimeiraParcela() {
        return descontoPrimeiraParcela;
    }

    public void setDescontoPrimeiraParcela(BigDecimal descontoPrimeiraParcela) {
        this.descontoPrimeiraParcela = descontoPrimeiraParcela;
    }

    public BigDecimal getPrimeiraParcelaDesconto() {
        return primeiraParcelaDesconto;
    }

    public void setPrimeiraParcelaDesconto(BigDecimal primeiraParcelaDesconto) {
        this.primeiraParcelaDesconto = primeiraParcelaDesconto;
    }

    public LocalDate getPrimeiraParcelaPagaEm() {
        return primeiraParcelaPagaEm;
    }

    public void setPrimeiraParcelaPagaEm(LocalDate primeiraParcelaPagaEm) {
        this.primeiraParcelaPagaEm = primeiraParcelaPagaEm;
    }

    public StatusFinanciamento getStatus() {
        return status;
    }

    public void setStatus(StatusFinanciamento status) {
        this.status = status;
    }
}
