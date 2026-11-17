package br.com.autosystem.parceiro;

import br.com.autosystem.commons.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Instituicao parceira: banco (financiamentos) ou administradora (grupos e cotas de consorcio). Nao se
// exclui: quem deixa de trabalhar com a loja fica inativo e nao entra em contrato ou cota nova.
@Entity
@Table(name = "parceiros")
public class Parceiro extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String nome;

    @Convert(converter = TipoParceiroConverter.class)
    @Column(nullable = false, length = 14)
    private TipoParceiro tipo;

    @Column(length = 14)
    private String cnpj;

    @Column(nullable = false)
    private boolean ativo = true;

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public TipoParceiro getTipo() {
        return tipo;
    }

    public void setTipo(TipoParceiro tipo) {
        this.tipo = tipo;
    }

    public String getCnpj() {
        return cnpj;
    }

    public void setCnpj(String cnpj) {
        this.cnpj = cnpj;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }
}
