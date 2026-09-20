package br.com.autosystem.commons.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// Forca a materializacao do token CSRF a cada requisicao, garantindo que o cookie XSRF-TOKEN
// (HttpOnly=false) seja enviado ao SPA, que o reenvia no header X-XSRF-TOKEN. Padrao Spring p/ SPA.
public class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken != null) {
            csrfToken.getToken(); // acessa o token -> o repositorio grava o cookie na resposta
        }
        filterChain.doFilter(request, response);
    }
}
