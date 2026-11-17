package br.com.autosystem.reserva;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.commons.BaseEntity;
import br.com.autosystem.funcionario.Funcionario;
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

// Reserva de um veiculo para um cliente, feita por um vendedor, com sinal e validade.
// Um veiculo tem N reservas no historico, mas no maximo uma ativa (indice unico parcial da V17).
@Entity
@Table(name = "reservas")
public class Reserva extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "veiculo_id", nullable = false)
    private Veiculo veiculo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendedor_id", nullable = false)
    private Funcionario vendedor;

    @Column(name = "valor_sinal", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorSinal;

    // Ultimo dia em que a reserva vale (inclusive).
    @Column(name = "valida_ate", nullable = false)
    private LocalDate validaAte;

    @Convert(converter = StatusReservaConverter.class)
    @Column(nullable = false, length = 10)
    private StatusReserva status;

    @Column(name = "motivo_cancelamento", length = 200)
    private String motivoCancelamento;

    // Ativa e dentro da validade: e so ela que segura o veiculo.
    public boolean vigenteEm(LocalDate dia) {
        return status == StatusReserva.ATIVA && !validaAte.isBefore(dia);
    }

    // O que a API mostra: uma ativa que passou da validade ja e expirada, mesmo antes da rotina
    // diaria gravar isso no banco.
    public StatusReserva situacaoEm(LocalDate dia) {
        return status == StatusReserva.ATIVA && validaAte.isBefore(dia) ? StatusReserva.EXPIRADA : status;
    }

    public Long getId() {
        return id;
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

    public BigDecimal getValorSinal() {
        return valorSinal;
    }

    public void setValorSinal(BigDecimal valorSinal) {
        this.valorSinal = valorSinal;
    }

    public LocalDate getValidaAte() {
        return validaAte;
    }

    public void setValidaAte(LocalDate validaAte) {
        this.validaAte = validaAte;
    }

    public StatusReserva getStatus() {
        return status;
    }

    public void setStatus(StatusReserva status) {
        this.status = status;
    }

    public String getMotivoCancelamento() {
        return motivoCancelamento;
    }

    public void setMotivoCancelamento(String motivoCancelamento) {
        this.motivoCancelamento = motivoCancelamento;
    }
}
