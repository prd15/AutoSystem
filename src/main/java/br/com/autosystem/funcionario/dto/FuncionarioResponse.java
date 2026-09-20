package br.com.autosystem.funcionario.dto;

import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.StatusFuncionario;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saida em snake_case (config global do Jackson). Datas em yyyy-mm-dd.
// 'acesso' descreve a conta de login do funcionario ({email, perfil, ativo}) ou null quando
// ele ainda nao tem acesso. O vinculo usuario<->funcionario entra no card B2; ate la 'acesso'
// e sempre null.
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
        Acesso acesso
) {
    public record Acesso(String email, String perfil, Boolean ativo) {
    }

    public static FuncionarioResponse from(Funcionario f) {
        // TODO(card B2): preencher 'acesso' a partir da conta de login vinculada.
        return new FuncionarioResponse(
                f.getId(), f.getNome(), f.getCpf(), f.getTelefone(), f.getEmail(),
                f.getCargo(), f.getComissao(), f.getStatus(), f.getDataAdmissao(), null);
    }
}
