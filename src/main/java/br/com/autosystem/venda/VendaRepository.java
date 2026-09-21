package br.com.autosystem.venda;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface VendaRepository extends JpaRepository<Venda, Long> {

    // @EntityGraph carrega veiculo+cliente na mesma consulta (evita N+1).
    @EntityGraph(attributePaths = {"veiculo", "cliente"})
    List<Venda> findByDataVendaBetweenOrderByDataVendaDescIdDesc(LocalDate de, LocalDate ate);

    @EntityGraph(attributePaths = {"veiculo", "cliente"})
    List<Venda> findAllByOrderByDataVendaDescIdDesc();

    // Filtra-vendedor por vinculo (vendedor_id): e o que vale para escopo/autorizacao, porque
    // nome se repete entre homonimos e muda quando o funcionario e renomeado.
    @EntityGraph(attributePaths = {"veiculo", "cliente"})
    List<Venda> findByVendedorIdOrderByDataVendaDescIdDesc(Long vendedorId);

    @EntityGraph(attributePaths = {"veiculo", "cliente"})
    List<Venda> findByVendedorIdAndDataVendaBetweenOrderByDataVendaDescIdDesc(Long vendedorId, LocalDate de, LocalDate ate);

    // Filtra-vendedor por nome: so os indicadores ainda usam (ver EscopoVendedor.filtro).
    @EntityGraph(attributePaths = {"veiculo", "cliente"})
    List<Venda> findByVendedorOrderByDataVendaDescIdDesc(String vendedor);

    @EntityGraph(attributePaths = {"veiculo", "cliente"})
    List<Venda> findByVendedorAndDataVendaBetweenOrderByDataVendaDescIdDesc(String vendedor, LocalDate de, LocalDate ate);

    @EntityGraph(attributePaths = {"veiculo", "cliente"})
    Optional<Venda> findById(Long id);

    // Venda vinculada a um veiculo (0..1, ja que veiculo_id e UNIQUE). Carrega o cliente
    // para montar o corpo do 409 na exclusao bloqueada.
    @EntityGraph(attributePaths = {"cliente"})
    Optional<Venda> findByVeiculoId(Long veiculoId);
}
