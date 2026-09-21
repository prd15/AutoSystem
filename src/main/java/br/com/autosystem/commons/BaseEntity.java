package br.com.autosystem.commons;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

// Auditoria automatica via JPA Auditing: preenche QUANDO (criado_em/atualizado_em) e QUEM
// (criado_por/atualizado_por, id do usuario logado via AuditorAware). Requer @EnableJpaAuditing
// (ja esta em AutoSystemApplication). Entidades mutaveis estendem esta classe; venda e append-only.
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @CreatedDate
    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @LastModifiedDate
    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    // Autor: id do usuario logado quando houver (nulo no seed e em operacoes sem sessao).
    @CreatedBy
    @Column(name = "criado_por", updatable = false)
    private Long criadoPor;

    @LastModifiedBy
    @Column(name = "atualizado_por")
    private Long atualizadoPor;

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public Instant getAtualizadoEm() {
        return atualizadoEm;
    }

    public Long getCriadoPor() {
        return criadoPor;
    }

    public Long getAtualizadoPor() {
        return atualizadoPor;
    }
}
