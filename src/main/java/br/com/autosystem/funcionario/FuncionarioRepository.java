package br.com.autosystem.funcionario;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuncionarioRepository extends JpaRepository<Funcionario, Long> {

    // CPF guardado so com digitos; a comparacao de unicidade usa o termo sem mascara.
    Optional<Funcionario> findByCpf(String cpf);

    // E-mail cadastral ja usado por OUTRO funcionario (o acesso de login nao pode repetir o e-mail cadastral
    // de outra pessoa).
    boolean existsByEmailAndIdNot(String email, Long id);

    // Listagem completa em ordem alfabetica (store.funcionarios()).
    List<Funcionario> findAllByOrderByNomeAsc();

    // Vendedores ativos para o registro de venda (store.vendedoresAtivos()).
    List<Funcionario> findByCargoAndStatusOrderByNomeAsc(Cargo cargo, StatusFuncionario status);
}
