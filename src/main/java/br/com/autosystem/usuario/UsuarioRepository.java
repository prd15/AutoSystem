package br.com.autosystem.usuario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    // Consultas derivadas (Spring Data gera SQL parametrizado — sem risco de SQL Injection).
    Optional<Usuario> findByEmail(String email);

    // Listagem sem busca na mesma ordem da busca (por nome), e nao na ordem fisica da tabela.
    List<Usuario> findAllByOrderByNomeAsc();

    List<Usuario> findByNomeContainingIgnoreCaseOrderByNomeAsc(String nome);

    // Conta de login vinculada a um funcionario (card B2).
    Optional<Usuario> findByFuncionarioId(Long funcionarioId);

    // Contas dos funcionarios de uma listagem, para preencher o campo 'acesso' sem N+1.
    List<Usuario> findByFuncionarioIdIn(Collection<Long> funcionarioIds);
}
