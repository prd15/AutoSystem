package br.com.autosystem.funcionario.dto;

import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.usuario.dto.AcessoResponse;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saida em snake_case (config global do Jackson). Datas em yyyy-mm-dd.
// 'acesso' descreve a conta de login do funcionario ({email, perfil, ativo}) ou null quando ele
// ainda nao tem acesso (vinculo criado no card B2 via POST /api/funcionarios/{id}/acesso).
public record FuncionarioResponse(
        Long id,
        String nome,
        String cpf,
        String telefone,
        String email,
        Cargo cargo,
        BigDecimal comissao,
        StatusFuncionario status,
        LocalDate dataAdmissao,
        AcessoResponse acesso
) {
    public static FuncionarioResponse from(Funcionario f) {
        return from(f, null);
    }

    public static FuncionarioResponse from(Funcionario f, AcessoResponse acesso) {
        return new FuncionarioResponse(
                f.getId(), f.getNome(), f.getCpf(), f.getTelefone(), f.getEmail(),
                f.getCargo(), f.getComissao(), f.getStatus(), f.getDataAdmissao(), acesso);
    }
}
