package br.com.autosystem.consorcio;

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

// Cota de consorcio. Relacoes com o lado "muitos" dono da FK: cliente, vendedor (opcional no banco),
// grupo e, quando a carta e usada numa venda, o veiculo. As taxas sao uma copia das do grupo na
// adesao (o contrato nao muda se o grupo mudar depois).
@Entity
@Table(name = "consorcios")
public class Consorcio extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "numero_cota", nullable = false, unique = true)
    private int numeroCota;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendedor_id")
    private Funcionario vendedor;

    // Administradora parceira com que a cota foi feita (a do grupo na adesao; V18).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "administradora_id", nullable = false)
    private Parceiro administradora;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grupo", nullable = false)
    private GrupoConsorcio grupo;

    @Column(name = "valor_carta", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorCarta;

    @Column(name = "taxa_administracao", nullable = false, precision = 5, scale = 2)
    private BigDecimal taxaAdministracao;

    @Column(name = "fundo_reserva", nullable = false, precision = 5, scale = 2)
    private BigDecimal fundoReserva;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal seguro;

    @Column(name = "valor_total_plano", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorTotalPlano;

    @Column(nullable = false)
    private int parcelas;

    @Column(name = "valor_parcela", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorParcela;

    @Column(name = "data_adesao", nullable = false)
    private LocalDate dataAdesao;

    // Vencimento da 1a parcela (V18) e o dia em que foi paga (nulo antes da confirmacao e no historico).
    @Column(name = "vencimento_primeira_parcela", nullable = false)
    private LocalDate vencimentoPrimeiraParcela;

    @Column(name = "primeira_parcela_paga_em")
    private LocalDate primeiraParcelaPagaEm;

    // % de desconto na 1a parcela, das Configuracoes na adesao (nao muda depois).
    @Column(name = "desconto_primeira_parcela", nullable = false, precision = 5, scale = 2)
    private BigDecimal descontoPrimeiraParcela = BigDecimal.ZERO;

    // Desconto em R$ dado na confirmacao (zero se pagou depois do vencimento); nulo antes de confirmar.
    @Column(name = "primeira_parcela_desconto", precision = 12, scale = 2)
    private BigDecimal primeiraParcelaDesconto;

    @Convert(converter = StatusConsorcioConverter.class)
    @Column(nullable = false, length = 30)
    private StatusConsorcio status = StatusConsorcio.EM_ANALISE;

    @Convert(converter = TipoLanceConverter.class)
    @Column(name = "tipo_lance", nullable = false, length = 10)
    private TipoLance tipoLance = TipoLance.SEM_LANCE;

    @Column(name = "valor_lance", precision = 12, scale = 2)
    private BigDecimal valorLance;

    @Column(name = "percentual_lance", precision = 5, scale = 2)
    private BigDecimal percentualLance;

    public BigDecimal getPercentualLance() { return percentualLance; }

    public void setPercentualLance(BigDecimal percentualLance) { this.percentualLance = percentualLance; }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "veiculo_id")
    private Veiculo veiculo;

    public Long getId() {
        return id;
    }

    public int getNumeroCota() {
        return numeroCota;
    }

    public void setNumeroCota(int numeroCota) {
        this.numeroCota = numeroCota;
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

    public Parceiro getAdministradora() {
        return administradora;
    }

    public void setAdministradora(Parceiro administradora) {
        this.administradora = administradora;
    }

    public GrupoConsorcio getGrupo() {
        return grupo;
    }

    public void setGrupo(GrupoConsorcio grupo) {
        this.grupo = grupo;
    }

    public BigDecimal getValorCarta() {
        return valorCarta;
    }

    public void setValorCarta(BigDecimal valorCarta) {
        this.valorCarta = valorCarta;
    }

    public BigDecimal getTaxaAdministracao() {
        return taxaAdministracao;
    }

    public void setTaxaAdministracao(BigDecimal taxaAdministracao) {
        this.taxaAdministracao = taxaAdministracao;
    }

    public BigDecimal getFundoReserva() {
        return fundoReserva;
    }

    public void setFundoReserva(BigDecimal fundoReserva) {
        this.fundoReserva = fundoReserva;
    }

    public BigDecimal getSeguro() {
        return seguro;
    }

    public void setSeguro(BigDecimal seguro) {
        this.seguro = seguro;
    }

    public BigDecimal getValorTotalPlano() {
        return valorTotalPlano;
    }

    public void setValorTotalPlano(BigDecimal valorTotalPlano) {
        this.valorTotalPlano = valorTotalPlano;
    }

    public int getParcelas() {
        return parcelas;
    }

    public void setParcelas(int parcelas) {
        this.parcelas = parcelas;
    }

    public BigDecimal getValorParcela() {
        return valorParcela;
    }

    public void setValorParcela(BigDecimal valorParcela) {
        this.valorParcela = valorParcela;
    }

    public LocalDate getDataAdesao() {
        return dataAdesao;
    }

    public void setDataAdesao(LocalDate dataAdesao) {
        this.dataAdesao = dataAdesao;
    }

    public StatusConsorcio getStatus() {
        return status;
    }

    public void setStatus(StatusConsorcio status) {
        this.status = status;
    }

    public TipoLance getTipoLance() {
        return tipoLance;
    }

    public void setTipoLance(TipoLance tipoLance) {
        this.tipoLance = tipoLance;
    }

    public BigDecimal getValorLance() {
        return valorLance;
    }

    // Quanto da carta sobra para comprar o veiculo (o lance embutido sai da propria carta).
    public BigDecimal getCreditoLiquido() {
        return LanceConsorcio.creditoLiquido(valorCarta, tipoLance, valorLance);
    }

    public void setValorLance(BigDecimal valorLance) {
        this.valorLance = valorLance;
    }

    public Veiculo getVeiculo() {
        return veiculo;
    }

    public void setVeiculo(Veiculo veiculo) {
        this.veiculo = veiculo;
    }

    public LocalDate getVencimentoPrimeiraParcela() {
        return vencimentoPrimeiraParcela;
    }

    public void setVencimentoPrimeiraParcela(LocalDate vencimentoPrimeiraParcela) {
        this.vencimentoPrimeiraParcela = vencimentoPrimeiraParcela;
    }

    public LocalDate getPrimeiraParcelaPagaEm() {
        return primeiraParcelaPagaEm;
    }

    public void setPrimeiraParcelaPagaEm(LocalDate primeiraParcelaPagaEm) {
        this.primeiraParcelaPagaEm = primeiraParcelaPagaEm;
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
}
