package br.com.autosystem.commons.security;

import br.com.autosystem.usuario.Usuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

// Grava o usuario autenticado na sessao HTTP: no login e sempre que o retrato guardado na sessao
// precisa ser refeito (dados da conta alterados, troca da propria senha).
@Component
public class ContextoDeSessao {

    private final SecurityContextRepository repository;

    public ContextoDeSessao(SecurityContextRepository repository) {
        this.repository = repository;
    }

    public void gravar(Authentication autenticacao, HttpServletRequest request, HttpServletResponse response) {
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(autenticacao);
        SecurityContextHolder.setContext(contexto);
        repository.saveContext(contexto, request, response);
    }

    // Refaz o retrato a partir do estado atual da conta, sem pedir a senha de novo.
    public void gravar(Usuario usuario, HttpServletRequest request, HttpServletResponse response) {
        UsuarioPrincipal principal = new UsuarioPrincipal(usuario);
        gravar(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()),
                request, response);
    }
}
