package br.com.autosystem.venda;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface VendaRepository extends JpaRepository<Venda, Long> {

    // @EntityGraph carrega veiculo, cliente e vendedor na mesma consulta (evita N+1). Financiamento e
    // consorcio ficam de fora: a listagem so usa os ids deles, que o proxy ja tem sem consultar.
    @EntityGraph(attributePaths = {"veiculo", "cliente", "vendedor"})
    List<Venda> findByDataVendaBetweenOrderByDataVendaDescIdDesc(LocalDate de, LocalDate ate);

    @EntityGraph(attributePaths = {"veiculo", "cliente", "vendedor"})
    List<Venda> findAllByOrderByDataVendaDescIdDesc();

    // Filtra-vendedor por vinculo (vendedor.id): e o que vale para escopo/autorizacao, porque
    // nome se repete entre homonimos e muda quando o funcionario e renomeado.
    @EntityGraph(attributePaths = {"veiculo", "cliente", "vendedor"})
    List<Venda> findByVendedorIdOrderByDataVendaDescIdDesc(Long vendedorId);

    @EntityGraph(attributePaths = {"veiculo", "cliente", "vendedor"})
    List<Venda> findByVendedorIdAndDataVendaBetweenOrderByDataVendaDescIdDesc(Long vendedorId, LocalDate de, LocalDate ate);

    @EntityGraph(attributePaths = {"veiculo", "cliente", "vendedor"})
    Optional<Venda> findById(Long id);

    // Venda vinculada a um veiculo (0..1, ja que veiculo_id e UNIQUE). Carrega o cliente
    // para montar o corpo do 409 na exclusao bloqueada.
    @EntityGraph(attributePaths = {"cliente"})
    Optional<Venda> findByVeiculoId(Long veiculoId);
}
