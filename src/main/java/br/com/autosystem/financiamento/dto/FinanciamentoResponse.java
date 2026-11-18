package br.com.autosystem.financiamento.dto;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.commons.AtrasoPrimeiraParcela;
import br.com.autosystem.commons.DescontoPrimeiraParcela;
import br.com.autosystem.financiamento.Financiamento;
import br.com.autosystem.financiamento.StatusFinanciamento;
import br.com.autosystem.veiculo.Veiculo;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saída em snake_case. Traz os campos do contrato como o store usa (ids, vendedor, status, valores)
// e também veiculo/cliente embutidos (formato do FinanciamentoDTO de frontend/src/api/tipos.ts),
// para a tela listar sem uma segunda chamada. "vendedor_id" e "vendedor" são o id e o nome do
// funcionário vinculado, ou null; é o id que separa homônimos. "banco_id" e "banco" são o id e o nome do
// banco parceiro. A 1a parcela (inicio = vencimento): desconto_primeira_parcela e o % gravado no contrato,
// primeira_parcela_com_desconto o que o cliente paga se pagar ate o vencimento; depois da confirmacao,
// primeira_parcela_desconto e primeira_parcela_valor_pago dizem o que valeu (desconto zero se pagou atrasado).
// em_atraso/dias_em_atraso: aguardando a 1a parcela com o vencimento ja passado.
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
        BigDecimal descontoPrimeiraParcela,
        BigDecimal primeiraParcelaComDesconto,
        LocalDate primeiraParcelaPagaEm,
        BigDecimal primeiraParcelaDesconto,
        BigDecimal primeiraParcelaValorPago,
        boolean emAtraso,
        long diasEmAtraso,
        VeiculoBreve veiculo,
        ClienteBreve cliente
) {
    public record VeiculoBreve(Long id, String marca, String modelo, Integer ano, String cor, String placa) {
    }

    public record ClienteBreve(Long id, String nome) {
    }

    // hoje: para dizer se a 1a parcela esta em atraso (vencida e nao confirmada).
    public static FinanciamentoResponse from(Financiamento f, LocalDate hoje) {
        long diasEmAtraso = AtrasoPrimeiraParcela.dias(
                f.getStatus() == StatusFinanciamento.AGUARDANDO_PRIMEIRA_PARCELA, f.getInicio(), hoje);
        Veiculo v = f.getVeiculo();
        Cliente c = f.getCliente();
        return new FinanciamentoResponse(
                f.getId(), c.getId(), v.getId(),
                f.getVendedor() == null ? null : f.getVendedor().getId(),
                f.getVendedor() == null ? null : f.getVendedor().getNome(),
                f.getBanco().getId(), f.getBanco().getNome(), f.getValorVeiculo(), f.getEntrada(), f.getValorFinanciado(),
                f.getParcelas(), f.getTaxaMensal(), f.getValorParcela(), f.getValorTotalFinanciamento(),
                f.getInicio(), f.getStatus(), f.getDescontoPrimeiraParcela(),
                DescontoPrimeiraParcela.parcelaComDesconto(f.getValorParcela(), f.getDescontoPrimeiraParcela()),
                f.getPrimeiraParcelaPagaEm(), f.getPrimeiraParcelaDesconto(),
                f.getPrimeiraParcelaDesconto() == null ? null : f.getValorParcela().subtract(f.getPrimeiraParcelaDesconto()),
                diasEmAtraso > 0, diasEmAtraso,
                new VeiculoBreve(v.getId(), v.getMarca(), v.getModelo(), v.getAno(), v.getCor(), v.getPlaca()),
                new ClienteBreve(c.getId(), c.getNome()));
    }
}
