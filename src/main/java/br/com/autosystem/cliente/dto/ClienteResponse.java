package br.com.autosystem.cliente.dto;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.commons.Fuso;

import java.time.LocalDate;

// Saida em snake_case. Datas em yyyy-mm-dd. Campos derivados (compras, total gasto, ultima
// compra) entram junto com a feature de Venda (dependem do relacionamento cliente 1--N venda).
public record ClienteResponse(
        Long id,
        String nome,
        String cpf,
        String telefone,
        String email,
        LocalDate criadoEm
) {
    public static ClienteResponse from(Cliente c) {
        return new ClienteResponse(
                c.getId(), c.getNome(), c.getCpf(), c.getTelefone(), c.getEmail(),
                Fuso.dataDe(c.getCriadoEm()));
    }
}
