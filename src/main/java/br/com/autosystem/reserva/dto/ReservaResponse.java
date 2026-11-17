package br.com.autosystem.reserva.dto;

import br.com.autosystem.commons.Fuso;
import br.com.autosystem.reserva.Reserva;
import br.com.autosystem.reserva.StatusReserva;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

// Saida das rotas de reserva, com veiculo e cliente embutidos como no historico de vendas.
// status e a situacao de hoje (uma ativa vencida ja sai "expirada"); dias_restantes so vem na ativa
// (0 = vence hoje).
public record ReservaResponse(
        Long id,
        StatusReserva status,
        LocalDate validaAte,
        Long diasRestantes,
        BigDecimal valorSinal,
        String motivoCancelamento,
        Long vendedorId,
        String vendedor,
        VeiculoBreve veiculo,
        ClienteBreve cliente,
        LocalDate criadoEm
) {

    public record VeiculoBreve(Long id, String marca, String modelo, Integer ano, String placa, BigDecimal preco) {
    }

    public record ClienteBreve(Long id, String nome) {
    }

    public static ReservaResponse from(Reserva r, LocalDate hoje) {
        StatusReserva situacao = r.situacaoEm(hoje);
        var v = r.getVeiculo();
        return new ReservaResponse(
                r.getId(),
                situacao,
                r.getValidaAte(),
                situacao == StatusReserva.ATIVA ? ChronoUnit.DAYS.between(hoje, r.getValidaAte()) : null,
                r.getValorSinal(),
                r.getMotivoCancelamento(),
                r.getVendedor().getId(),
                r.getVendedor().getNome(),
                new VeiculoBreve(v.getId(), v.getMarca(), v.getModelo(), v.getAno(), v.getPlaca(), v.getPreco()),
                new ClienteBreve(r.getCliente().getId(), r.getCliente().getNome()),
                Fuso.dataDe(r.getCriadoEm())
        );
    }
}
