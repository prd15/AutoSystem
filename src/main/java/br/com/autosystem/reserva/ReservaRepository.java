package br.com.autosystem.reserva;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    // Historico, mais recentes primeiro, ja com veiculo, cliente e vendedor (a lista mostra os tres).
    // vendedorId nulo = todos (admin/gerente); veiculoId nulo = qualquer veiculo.
    @Query("""
            select r from Reserva r join fetch r.veiculo join fetch r.cliente join fetch r.vendedor
             where (:vendedorId is null or r.vendedor.id = :vendedorId)
               and (:veiculoId is null or r.veiculo.id = :veiculoId)
             order by r.criadoEm desc, r.id desc""")
    List<Reserva> listar(@Param("vendedorId") Long vendedorId, @Param("veiculoId") Long veiculoId);

    Optional<Reserva> findByVeiculoIdAndStatus(Long veiculoId, StatusReserva status);

    // Veiculos cuja reserva ativa passou da validade: a rotina diaria e a leitura as expiram.
    @Query("select r.veiculo.id from Reserva r where r.status = :ativa and r.validaAte < :hoje")
    List<Long> veiculosComReservaVencida(@Param("ativa") StatusReserva ativa, @Param("hoje") LocalDate hoje);

    // So o id do veiculo, para o cancelamento travar o veiculo antes de ler a reserva (mesma ordem da venda).
    @Query("select r.veiculo.id from Reserva r where r.id = :id")
    Optional<Long> veiculoDaReserva(@Param("id") Long id);
}
