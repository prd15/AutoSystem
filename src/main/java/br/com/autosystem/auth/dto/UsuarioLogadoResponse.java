package br.com.autosystem.auth.dto;

import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;

import java.math.BigDecimal;

// Usuario da sessao (retorno de login e de GET /api/auth/eu). Traz o funcionario vinculado
// (ou null) para o front montar o cabecalho/perfil sem uma segunda chamada.
public record UsuarioLogadoResponse(
        Long id,
        String nome,
        String email,
        Perfil perfil,
        Boolean ativo,
        Long funcionarioId,
        Funcionario funcionario
) {
    // Bloco 'funcionario' enxuto (nao expoe cpf/telefone da pessoa no payload de sessao).
    public record Funcionario(Long id, String nome, Cargo cargo, BigDecimal comissao) {
    }

    public static UsuarioLogadoResponse from(Usuario u, br.com.autosystem.funcionario.Funcionario f) {
        Funcionario funcionario = (f == null) ? null
                : new Funcionario(f.getId(), f.getNome(), f.getCargo(), f.getComissao());
        return new UsuarioLogadoResponse(
                u.getId(), u.getNome(), u.getEmail(), u.getPerfil(), u.getAtivo(),
                u.getFuncionarioId(), funcionario);
    }
}
