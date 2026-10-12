package br.com.autosystem.commons.security;

import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

// Principal autenticado guardado na sessao. Alem do contrato do Spring (UserDetails), carrega o
// id, o perfil e o funcionario vinculado, para os controllers lerem o usuario logado sem ir ao banco.
public class UsuarioPrincipal implements UserDetails {

    private final Long id;
    private final String email;
    private final String senhaHash;
    private final Perfil perfil;
    private final boolean ativo;
    private final Long funcionarioId;

    public UsuarioPrincipal(Usuario usuario) {
        this.id = usuario.getId();
        this.email = usuario.getEmail();
        this.senhaHash = usuario.getSenha();
        this.perfil = usuario.getPerfil();
        this.ativo = Boolean.TRUE.equals(usuario.getAtivo());
        this.funcionarioId = usuario.getFuncionarioId();
    }

    public Long getId() {
        return id;
    }

    public Perfil getPerfil() {
        return perfil;
    }

    public Long getFuncionarioId() {
        return funcionarioId;
    }

    // A conta continua ativa e com a mesma senha de quando este retrato foi tirado? Se nao, a
    // sessao que o guarda deixa de valer (RevalidacaoDeSessaoFilter).
    public boolean mesmaCredencial(Usuario usuario) {
        return Boolean.TRUE.equals(usuario.getAtivo()) && senhaHash.equals(usuario.getSenha());
    }

    // Os dados que o retrato carrega continuam os mesmos na conta? Se nao, ele e refeito.
    public boolean mesmosDados(Usuario usuario) {
        return email.equals(usuario.getEmail())
                && perfil == usuario.getPerfil()
                && Objects.equals(funcionarioId, usuario.getFuncionarioId());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // Perfil ADMIN -> ROLE_ADMIN (hasRole no matcher). Nome do enum em MAIUSCULO.
        return List.of(new SimpleGrantedAuthority("ROLE_" + perfil.name()));
    }

    @Override
    public String getPassword() {
        return senhaHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        // Conta inativa -> DisabledException no login (mapeado para 403 "usuario inativo").
        return ativo;
    }
}
