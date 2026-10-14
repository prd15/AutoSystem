package br.com.autosystem.commons.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

// 401/403 barrados pelos filtros do Spring Security, antes do Spring MVC: escreve o mesmo
// ProblemDetail { erro } que o GlobalExceptionHandler devolve, para o front ler todo erro igual.
@Component
public class ErrosDeAcesso implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public ErrosDeAcesso(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // 401: sem sessao valida em rota protegida. Mensagem generica; o /login devolve a sua propria.
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException ex) throws IOException {
        escrever(request, response, HttpStatus.UNAUTHORIZED, "Não autorizado", "Autenticação necessária.");
    }

    // 403: logado, mas sem permissao para a rota/perfil. Token CSRF ausente ou vencido tambem cai
    // aqui, mas nao e falta de permissao: basta recarregar a pagina para receber um token novo.
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {
        String mensagem = ex instanceof CsrfException
                ? "Não foi possível validar a sua sessão. Recarregue a página e tente novamente."
                : "Você não tem permissão para acessar este recurso.";
        escrever(request, response, HttpStatus.FORBIDDEN, "Acesso negado", mensagem);
    }

    private void escrever(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
                          String titulo, String mensagem) throws IOException {
        ProblemDetail pd = ProblemDetail.forStatus(status);
        pd.setTitle(titulo);
        pd.setInstance(URI.create(request.getRequestURI()));
        pd.setProperty("erro", mensagem);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), pd);
    }
}
