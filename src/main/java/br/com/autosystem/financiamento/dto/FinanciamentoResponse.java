package br.com.autosystem.financiamento.dto;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.financiamento.Financiamento;
import br.com.autosystem.financiamento.StatusFinanciamento;
import br.com.autosystem.veiculo.Veiculo;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saída em snake_case. Traz os campos do contrato como o store usa (ids, vendedor, status, valores)
// e também veiculo/cliente embutidos (formato do FinanciamentoDTO de frontend/src/api/tipos.ts),
// para a tela listar sem uma segunda chamada. "vendedor_id" e "vendedor" são o id e o nome do
// funcionário vinculado, ou null; é o id que separa homônimos. "banco_id" e "banco" são o id e o nome do
// banco parceiro.
public record FinanciamentoResponse(
        Long id,
        Long clienteId,
        Long veiculoId,
        Long vendedorId,
        String vendedor,
        Long bancoId,
        String banco,
        BigDecimal valorVeiculo,
        BigDecimal entrada,
        BigDecimal valorFinanciado,
        int parcelas,
        BigDecimal taxaMensal,
        BigDecimal valorParcela,
        BigDecimal valorTotalFinanciamento,
        LocalDate inicio,
        StatusFinanciamento status,
        LocalDate primeiraParcelaPagaEm,
        VeiculoBreve veiculo,
        ClienteBreve cliente
) {
    public record VeiculoBreve(Long id, String marca, String modelo, Integer ano, String cor, String placa) {
    }

    public record ClienteBreve(Long id, String nome) {
    }

    public static FinanciamentoResponse from(Financiamento f) {
        Veiculo v = f.getVeiculo();
        Cliente c = f.getCliente();
        return new FinanciamentoResponse(
                f.getId(), c.getId(), v.getId(),
                f.getVendedor() == null ? null : f.getVendedor().getId(),
                f.getVendedor() == null ? null : f.getVendedor().getNome(),
                f.getBanco().getId(), f.getBanco().getNome(), f.getValorVeiculo(), f.getEntrada(), f.getValorFinanciado(),
                f.getParcelas(), f.getTaxaMensal(), f.getValorParcela(), f.getValorTotalFinanciamento(),
                f.getInicio(), f.getStatus(), f.getPrimeiraParcelaPagaEm(),
                new VeiculoBreve(v.getId(), v.getMarca(), v.getModelo(), v.getAno(), v.getCor(), v.getPlaca()),
                new ClienteBreve(c.getId(), c.getNome()));
    }
}
