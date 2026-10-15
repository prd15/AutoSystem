package br.com.autosystem.commons.security;

import br.com.autosystem.usuario.Usuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.stereotype.Component;

import java.util.List;

// Grava o usuario autenticado na sessao HTTP: no login e sempre que o retrato guardado na sessao
// precisa ser refeito (dados da conta alterados, troca da propria senha).
@Component
public class ContextoDeSessao {

    private final SecurityContextRepository repository;
    private final SessionAuthenticationStrategy aoEntrar;

    public ContextoDeSessao(SecurityContextRepository repository, CsrfTokenRepository csrfTokenRepository) {
        this.repository = repository;
        // O que o formLogin do Spring faria e o login proprio (AuthController) nao fazia: sessao com
        // ID novo (quem conhecia o ID de antes do login nao entra junto) e token CSRF novo.
        CsrfAuthenticationStrategy novoTokenCsrf = new CsrfAuthenticationStrategy(csrfTokenRepository);
        novoTokenCsrf.setRequestHandler(new CsrfTokenRequestAttributeHandler());
        this.aoEntrar = new CompositeSessionAuthenticationStrategy(
                List.of(new ChangeSessionIdAuthenticationStrategy(), novoTokenCsrf));
    }

    // Login: troca o ID da sessao (se ja havia uma) e o token CSRF antes de gravar o usuario nela.
    public void iniciar(Authentication autenticacao, HttpServletRequest request, HttpServletResponse response) {
        aoEntrar.onAuthentication(autenticacao, request, response);
        // O token novo so e gerado quando alguem o le; lendo aqui, o cookie XSRF-TOKEN novo ja sai
        // nesta resposta, e a primeira escrita depois do login nao fica sem token.
        CsrfToken tokenCsrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (tokenCsrf != null) {
            tokenCsrf.getToken();
        }
        gravar(autenticacao, request, response);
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
