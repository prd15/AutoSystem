package br.com.autosystem.venda.dto;

import br.com.autosystem.commons.Fuso;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.Venda;

import java.math.BigDecimal;
import java.time.LocalDate;

// Item do historico de vendas (GET /api/vendas): traz veiculo e cliente embutidos (evita N+1 no
// front) e a diferenca (valor negociado - preco de tabela). Negativo = desconto, positivo = agio,
// zero = venda no preco de tabela. Decisao b) do P.O. de 18/09/2026; a tela de Vendas mostra
// "Desconto" quando o valor e negativo e "Acima da tabela" quando e positivo.
// "vendedor_id" e "vendedor" sao o id e o nome do funcionario vinculado; e o id que separa homonimos.
public record VendaResponse(
        Long id,
        LocalDate dataVenda,
        Long vendedorId,
        String vendedor,
        BigDecimal valorVenda,
        FormaPagamentoVenda formaPagamento,
        Long financiamentoId,
        Long consorcioId,
        BigDecimal diferenca,
        VeiculoBreve veiculo,
        ClienteBreve cliente,
        LocalDate criadoEm
) {

    public record VeiculoBreve(Long id, String marca, String modelo, Integer ano, String placa, BigDecimal preco) {
    }

    public record ClienteBreve(Long id, String nome) {
    }

    public static VendaResponse from(Venda v) {
        return new VendaResponse(
                v.getId(),
                v.getDataVenda(),
                v.getVendedor().getId(),
                v.getVendedor().getNome(),
                v.getValorVenda(),
                v.getFormaPagamento(),
                v.getFinanciamento() == null ? null : v.getFinanciamento().getId(),
                v.getConsorcio() == null ? null : v.getConsorcio().getId(),
                v.getValorVenda().subtract(v.getVeiculo().getPreco()),
                new VeiculoBreve(v.getVeiculo().getId(), v.getVeiculo().getMarca(), v.getVeiculo().getModelo(),
                        v.getVeiculo().getAno(), v.getVeiculo().getPlaca(), v.getVeiculo().getPreco()),
                new ClienteBreve(v.getCliente().getId(), v.getCliente().getNome()),
                Fuso.dataDe(v.getCriadoEm())
        );
    }
}
