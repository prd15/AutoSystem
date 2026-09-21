package br.com.autosystem.configuracao;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ConfiguracaoRepository extends JpaRepository<Configuracao, Long> {

    // A tabela tem um unico registro; pega o primeiro (seed da migration).
    Optional<Configuracao> findTopByOrderByIdAsc();
}
