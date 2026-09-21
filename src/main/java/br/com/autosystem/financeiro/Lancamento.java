package br.com.autosystem.financeiro;

import br.com.autosystem.commons.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

// Lancamento do fluxo de caixa. Guardamos vencimento e pago_em SEPARADOS; o campo "data" que o
// front usa e derivado (pago_em quando pago, senao vencimento). Lancamentos gerados por venda
// (venda_id != null) nao podem ser excluidos e so aceitam edicao de status/forma/data.
@Entity
@Table(name = "lancamentos")
public class Lancamento extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Convert(converter = TipoLancamentoConverter.class)
    @Column(nullable = false, length = 10)
    private TipoLancamento tipo;

    @Convert(converter = CategoriaLancamentoConverter.class)
    @Column(nullable = false, length = 20)
    private CategoriaLancamento categoria;

    @Column(nullable = false, length = 200)
    private String descricao;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false)
    private LocalDate vencimento;

    @Column(name = "pago_em")
    private LocalDate pagoEm;

    @Convert(converter = StatusLancamentoConverter.class)
    @Column(nullable = false, length = 10)
    private StatusLancamento status = StatusLancamento.PENDENTE;

    @Convert(converter = FormaPagamentoConverter.class)
    @Column(length = 20)
    private FormaPagamento forma;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "veiculo_id")
    private Long veiculoId;

    @Column(name = "vendedor_id")
    private Long vendedorId;

    // "data" que o front consome: pago_em quando pago, senao o vencimento.
    public LocalDate getData() {
        return status == StatusLancamento.PAGO && pagoEm != null ? pagoEm : vencimento;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public TipoLancamento getTipo() {
        return tipo;
    }

    public void setTipo(TipoLancamento tipo) {
        this.tipo = tipo;
    }

    public CategoriaLancamento getCategoria() {
        return categoria;
    }

    public void setCategoria(CategoriaLancamento categoria) {
        this.categoria = categoria;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public LocalDate getVencimento() {
        return vencimento;
    }

    public void setVencimento(LocalDate vencimento) {
        this.vencimento = vencimento;
    }

    public LocalDate getPagoEm() {
        return pagoEm;
    }

    public void setPagoEm(LocalDate pagoEm) {
        this.pagoEm = pagoEm;
    }

    public StatusLancamento getStatus() {
        return status;
    }

    public void setStatus(StatusLancamento status) {
        this.status = status;
    }

    public FormaPagamento getForma() {
        return forma;
    }

    public void setForma(FormaPagamento forma) {
        this.forma = forma;
    }

    public Long getVendaId() {
        return vendaId;
    }

    public void setVendaId(Long vendaId) {
        this.vendaId = vendaId;
    }

    public Long getVeiculoId() {
        return veiculoId;
    }

    public void setVeiculoId(Long veiculoId) {
        this.veiculoId = veiculoId;
    }

    public Long getVendedorId() {
        return vendedorId;
    }

    public void setVendedorId(Long vendedorId) {
        this.vendedorId = vendedorId;
    }
}
