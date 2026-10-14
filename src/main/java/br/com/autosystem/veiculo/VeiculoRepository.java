package br.com.autosystem.veiculo;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface VeiculoRepository
        extends JpaRepository<Veiculo, Long>, JpaSpecificationExecutor<Veiculo> {

    Optional<Veiculo> findByPlaca(String placa);

    long countByStatus(StatusVeiculo status);

    // Vendaveis = tudo que ainda nao foi vendido (disponivel ou reservado). Ordena para a
    // selecao no registro de venda ficar estavel.
    List<Veiculo> findByStatusNotOrderByMarcaAscModeloAsc(StatusVeiculo status);

    @Query("select distinct v.marca from Veiculo v order by v.marca")
    List<String> buscarMarcas();

    // Valor imobilizado em estoque = soma dos precos que NAO estao vendidos.
    @Query("select coalesce(sum(v.preco), 0) from Veiculo v where v.status <> :status")
    BigDecimal somarPrecoExcetoStatus(@Param("status") StatusVeiculo status);

    // Contrato de financiamento (de qualquer situacao) do veiculo: a FK e RESTRICT, entao o veiculo
    // nao pode ser excluido. JPQL sobre Financiamento, sem o pacote veiculo depender de financiamento.
    @Query("SELECT count(f) > 0 FROM Financiamento f WHERE f.veiculo.id = :id")
    boolean temFinanciamento(@Param("id") Long id);

    // Trava a linha (SELECT ... FOR UPDATE) no registro de venda: duas vendas simultaneas do mesmo
    // veiculo passam uma de cada vez, e a segunda ja o encontra vendido (409 com a mensagem certa).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Veiculo v where v.id = :id")
    Optional<Veiculo> travarPorId(@Param("id") Long id);
}
