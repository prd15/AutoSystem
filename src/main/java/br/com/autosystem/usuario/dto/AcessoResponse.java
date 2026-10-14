package br.com.autosystem.usuario.dto;

import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;

// Saida de POST /api/funcionarios/{id}/acesso e do bloco 'acesso' do funcionario.
// Nunca inclui a senha. perfil sai em minusculo (via @JsonValue de Perfil).
public record AcessoResponse(String email, Perfil perfil, Boolean ativo) {

    public static AcessoResponse from(Usuario u) {
        return new AcessoResponse(u.getEmail(), u.getPerfil(), u.getAtivo());
    }

    // Conta de administrador vista por quem nao e admin: sem o e-mail de login.
    public static AcessoResponse protegida(Usuario u) {
        return new AcessoResponse(null, u.getPerfil(), u.getAtivo());
    }
}
