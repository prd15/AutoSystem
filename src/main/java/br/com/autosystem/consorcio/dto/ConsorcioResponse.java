package br.com.autosystem.consorcio.dto;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.commons.AtrasoPrimeiraParcela;
import br.com.autosystem.commons.DescontoPrimeiraParcela;
import br.com.autosystem.consorcio.Consorcio;
import br.com.autosystem.consorcio.StatusConsorcio;
import br.com.autosystem.consorcio.TipoLance;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saída em snake_case, com os campos do tipo Consorcio do front (store.ts) e o cliente embutido
// (para listar sem segunda chamada). "vendedor_id" e "vendedor" são o id e o nome do funcionário
// vinculado: é o id que separa homônimos e diz à edição qual vendedor está na cota, mesmo desligado.
// "administradora_id" e "administradora" são a administradora parceira com que a cota foi feita. A 1a parcela
// segue o padrao do financiamento: % gravado, parcela com desconto, o que valeu na confirmacao e o atraso.
// "grupo" é o código. "credito_liquido" é o que sobra da carta para a compra: carta − lance, quando o
// lance é embutido.
public record ConsorcioResponse(
        Long id,
        int numeroCota,
        Long clienteId,
        Long vendedorId,
        String vendedor,
        Long administradoraId,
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
        LocalDate vencimentoPrimeiraParcela,
        BigDecimal descontoPrimeiraParcela,
        BigDecimal primeiraParcelaComDesconto,
        LocalDate primeiraParcelaPagaEm,
        BigDecimal primeiraParcelaDesconto,
        BigDecimal primeiraParcelaValorPago,
        boolean emAtraso,
        long diasEmAtraso,
        StatusConsorcio status,
        TipoLance tipoLance,
        BigDecimal valorLance,
        BigDecimal percentualLance,
        BigDecimal creditoLiquido,
        Long veiculoId,
        ClienteBreve cliente
) {
    public record ClienteBreve(Long id, String nome) {
    }

    // hoje: para dizer se a 1a parcela esta em atraso (vencida e nao confirmada).
    public static ConsorcioResponse from(Consorcio c, LocalDate hoje) {
        Cliente cliente = c.getCliente();
        long diasEmAtraso = AtrasoPrimeiraParcela.dias(
                c.getStatus() == StatusConsorcio.AGUARDANDO_PRIMEIRA_PARCELA, c.getVencimentoPrimeiraParcela(), hoje);
        return new ConsorcioResponse(
                c.getId(), c.getNumeroCota(), cliente.getId(),
                c.getVendedor() == null ? null : c.getVendedor().getId(),
                c.getVendedor() == null ? null : c.getVendedor().getNome(),
                c.getAdministradora().getId(), c.getAdministradora().getNome(), c.getGrupo().getCodigo(), c.getValorCarta(),
                c.getTaxaAdministracao(), c.getFundoReserva(), c.getSeguro(), c.getValorTotalPlano(),
                c.getParcelas(), c.getValorParcela(), c.getDataAdesao(), c.getVencimentoPrimeiraParcela(),
                c.getDescontoPrimeiraParcela(),
                DescontoPrimeiraParcela.parcelaComDesconto(c.getValorParcela(), c.getDescontoPrimeiraParcela()),
                c.getPrimeiraParcelaPagaEm(), c.getPrimeiraParcelaDesconto(),
                c.getPrimeiraParcelaDesconto() == null ? null : c.getValorParcela().subtract(c.getPrimeiraParcelaDesconto()),
                diasEmAtraso > 0, diasEmAtraso, c.getStatus(), c.getTipoLance(),
                c.getValorLance(), percentualDoLance(c), c.getCreditoLiquido(), c.getVeiculo() == null ? null : c.getVeiculo().getId(),
                new ClienteBreve(cliente.getId(), cliente.getNome()));
    }

    // Null no histórico sem percentual conhecido: nunca inferir o original do valor arredondado.
    private static BigDecimal percentualDoLance(Consorcio c) {
        return c.getTipoLance() == TipoLance.FIXO ? c.getPercentualLance() : null;
    }
}
