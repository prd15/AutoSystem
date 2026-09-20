package br.com.autosystem.usuario.dto;

import br.com.autosystem.commons.Fuso;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;

import java.time.LocalDate;

// Dados de saida. Nunca inclui a senha. JSON em snake_case; datas em yyyy-mm-dd.
public record UsuarioResponse(
        Long id,
        String nome,
        String email,
        Perfil perfil,
        Boolean ativo,
        LocalDate criadoEm,
        LocalDate atualizadoEm
) {
    public static UsuarioResponse from(Usuario u) {
        return new UsuarioResponse(
                u.getId(),
                u.getNome(),
                u.getEmail(),
                u.getPerfil(),
                u.getAtivo(),
                Fuso.dataDe(u.getCriadoEm()),
                Fuso.dataDe(u.getAtualizadoEm())
        );
    }
}
