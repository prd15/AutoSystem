package br.com.autosystem.consorcio.dto;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.consorcio.Consorcio;
import br.com.autosystem.consorcio.StatusConsorcio;
import br.com.autosystem.consorcio.TipoLance;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saída em snake_case, com os campos do tipo Consorcio do front (store.ts) e o cliente embutido
// (para listar sem segunda chamada). "vendedor" é o nome do funcionário vinculado; "grupo", o código.
// "credito_liquido" é o que sobra da carta para a compra: carta − lance, quando o lance é embutido.
public record ConsorcioResponse(
        Long id,
        int numeroCota,
        Long clienteId,
        String vendedor,
        String administradora,
        String grupo,
        BigDecimal valorCarta,
        BigDecimal taxaAdministracao,
        BigDecimal fundoReserva,
        BigDecimal seguro,
        BigDecimal valorTotalPlano,
        int parcelas,
        BigDecimal valorParcela,
        LocalDate dataAdesao,
        StatusConsorcio status,
        TipoLance tipoLance,
        BigDecimal valorLance,
        BigDecimal creditoLiquido,
        Long veiculoId,
        ClienteBreve cliente
) {
    public record ClienteBreve(Long id, String nome) {
    }

    public static ConsorcioResponse from(Consorcio c) {
        Cliente cliente = c.getCliente();
        return new ConsorcioResponse(
                c.getId(), c.getNumeroCota(), cliente.getId(),
                c.getVendedor() == null ? null : c.getVendedor().getNome(),
                c.getAdministradora(), c.getGrupo().getCodigo(), c.getValorCarta(),
                c.getTaxaAdministracao(), c.getFundoReserva(), c.getSeguro(), c.getValorTotalPlano(),
                c.getParcelas(), c.getValorParcela(), c.getDataAdesao(), c.getStatus(), c.getTipoLance(),
                c.getValorLance(), c.getCreditoLiquido(), c.getVeiculo() == null ? null : c.getVeiculo().getId(),
                new ClienteBreve(cliente.getId(), cliente.getNome()));
    }
}
