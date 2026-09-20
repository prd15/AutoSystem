package br.com.autosystem.cliente.dto;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.commons.Fuso;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saida em snake_case. Datas em yyyy-mm-dd. Campos derivados (compras, total_gasto,
// ultima_compra) vêm do relacionamento cliente 1--N venda (LEFT JOIN, sem N+1).
public record ClienteResponse(
        Long id,
        String nome,
        String cpf,
        String telefone,
        String email,
        LocalDate criadoEm,
        long compras,
        BigDecimal totalGasto,
        LocalDate ultimaCompra
) {
    // Cliente recem-criado: ainda nao tem venda, entao os derivados sao 0 / 0.00 / null.
    public static ClienteResponse semCompras(Cliente c) {
        return new ClienteResponse(
                c.getId(), c.getNome(), c.getCpf(), c.getTelefone(), c.getEmail(),
                Fuso.dataDe(c.getCriadoEm()), 0L, new BigDecimal("0.00"), null);
    }
}
