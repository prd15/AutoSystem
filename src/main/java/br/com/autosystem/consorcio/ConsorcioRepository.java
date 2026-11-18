package br.com.autosystem.consorcio;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ConsorcioRepository extends JpaRepository<Consorcio, Long> {

    // @EntityGraph traz cliente, vendedor e grupo na mesma consulta (sem N+1 na listagem).
    @EntityGraph(attributePaths = {"cliente", "vendedor", "grupo", "veiculo", "administradora"})
    List<Consorcio> findAllByOrderByDataAdesaoDescIdDesc();

    // Filtra-vendedor por vinculo (vendedor.id), como em vendas e financiamentos.
    @EntityGraph(attributePaths = {"cliente", "vendedor", "grupo", "veiculo", "administradora"})
    List<Consorcio> findByVendedorIdOrderByDataAdesaoDescIdDesc(Long vendedorId);

    @EntityGraph(attributePaths = {"cliente", "vendedor", "grupo", "veiculo", "administradora"})
    Optional<Consorcio> findById(Long id);

    // Números já usados, para sortear uma cota livre de uma vez (store.gerarNumeroCota).
    @Query("SELECT c.numeroCota FROM Consorcio c")
    Set<Integer> numerosDeCotaEmUso();

    // Trava a cota (SELECT ... FOR UPDATE) quando ela e usada numa venda, para duas vendas
    // simultaneas nao usarem a mesma carta. Sem joins, como em FinanciamentoRepository.travarPorId.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Consorcio c WHERE c.id = :id")
    Optional<Consorcio> travarPorId(@Param("id") Long id);
}
