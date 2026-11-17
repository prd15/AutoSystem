package br.com.autosystem.financiamento;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FinanciamentoRepository extends JpaRepository<Financiamento, Long> {

    // @EntityGraph traz cliente, veiculo e vendedor na mesma consulta (sem N+1 na listagem).
    @EntityGraph(attributePaths = {"cliente", "veiculo", "vendedor", "banco"})
    List<Financiamento> findAllByOrderByInicioDescIdDesc();

    // Filtra-vendedor por vinculo (vendedor.id), como em vendas.
    @EntityGraph(attributePaths = {"cliente", "veiculo", "vendedor", "banco"})
    List<Financiamento> findByVendedorIdOrderByInicioDescIdDesc(Long vendedorId);

    @EntityGraph(attributePaths = {"cliente", "veiculo", "vendedor", "banco"})
    Optional<Financiamento> findById(Long id);

    // O contrato pagou uma venda (vendas.financiamento_id)? Consulta pela entidade Venda so no JPQL,
    // sem o pacote financiamento depender do pacote venda.
    @Query("SELECT count(v) > 0 FROM Venda v WHERE v.financiamento.id = :id")
    boolean pagouUmaVenda(@Param("id") Long id);

    // "Este veiculo ja possui um financiamento ativo": qualquer contrato nao cancelado.
    boolean existsByVeiculoIdAndStatusNot(Long veiculoId, StatusFinanciamento status);

    // Trava a linha (SELECT ... FOR UPDATE) nas operacoes que mudam contador/status, para duas
    // atualizacoes simultaneas nao se sobreporem. Sem joins: o FOR UPDATE nao vale no lado anulavel
    // de um outer join (vendedor); as relacoes carregam sob demanda dentro da transacao.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Financiamento f WHERE f.id = :id")
    Optional<Financiamento> travarPorId(@Param("id") Long id);
}
