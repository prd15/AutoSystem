package br.com.autosystem.consorcio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

// Grupo de consorcio (dado de referencia semeado na V10): limite da carta e taxas em percentual.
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
}
