package br.com.autosystem.consorcio;

import br.com.autosystem.parceiro.Parceiro;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

// Grupo de consorcio (dado de referencia semeado na V10): limite da carta, taxas e regras de lance
// (V12), tudo em percentual.
// Somente leitura pela API.
@Entity
@Table(name = "consorcio_grupos")
public class GrupoConsorcio {

    @Id
    @Column(length = 20)
    private String codigo;

    @Column(nullable = false, length = 100)
    private String descricao;

    @Column(name = "limite_carta", nullable = false, precision = 12, scale = 2)
    private BigDecimal limiteCarta;

    @Column(name = "taxa_administracao", nullable = false, precision = 5, scale = 2)
    private BigDecimal taxaAdministracao;

    @Column(name = "fundo_reserva", nullable = false, precision = 5, scale = 2)
    private BigDecimal fundoReserva;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal seguro;

    // Lance fixo do grupo: este percentual da carta, nem mais nem menos.
    @Column(name = "lance_fixo_percentual", nullable = false, precision = 5, scale = 2)
    private BigDecimal lanceFixoPercentual;

    // Teto do lance embutido: ate este percentual da carta pode ser usado como lance.
    @Column(name = "lance_embutido_maximo", nullable = false, precision = 5, scale = 2)
    private BigDecimal lanceEmbutidoMaximo;

    // Administradora parceira dona do grupo (V18). Nula ate o admin vincular uma: sem ela o grupo nao aceita
    // cota nova.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "administradora_id")
    private Parceiro administradora;

    public String getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public BigDecimal getLimiteCarta() {
        return limiteCarta;
    }

    public BigDecimal getTaxaAdministracao() {
        return taxaAdministracao;
    }

    public BigDecimal getFundoReserva() {
        return fundoReserva;
    }

    public BigDecimal getSeguro() {
        return seguro;
    }

    public BigDecimal getLanceFixoPercentual() {
        return lanceFixoPercentual;
    }

    public BigDecimal getLanceEmbutidoMaximo() {
        return lanceEmbutidoMaximo;
    }

    public Parceiro getAdministradora() {
        return administradora;
    }

    public void setAdministradora(Parceiro administradora) {
        this.administradora = administradora;
    }
}
