package br.com.autosystem.consorcio;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GrupoConsorcioRepository extends JpaRepository<GrupoConsorcio, String> {

    // Ordem do seletor da tela: do menor limite de carta para o maior.
    @EntityGraph(attributePaths = "administradora")
    List<GrupoConsorcio> findAllByOrderByLimiteCartaAsc();
}
