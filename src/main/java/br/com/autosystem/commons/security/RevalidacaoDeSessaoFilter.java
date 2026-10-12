package br.com.autosystem.commons.security;

import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// A sessao guarda um retrato do usuario (UsuarioPrincipal), tirado no login. Este filtro confere o
// retrato com o banco a cada requisicao, para que o gerenciamento de acesso valha na hora:
//   - conta desativada, removida ou com a senha trocada -> a sessao e encerrada (a rota responde 401);
//   - perfil, e-mail ou vinculo com funcionario alterados -> o retrato e refeito, sem novo login.
// Custa uma consulta por id a cada requisicao autenticada; os arquivos do front ficam de fora.
public class RevalidacaoDeSessaoFilter extends OncePerRequestFilter {

    private final UsuarioRepository usuarioRepository;
    private final ContextoDeSessao contextoDeSessao;

    public RevalidacaoDeSessaoFilter(UsuarioRepository usuarioRepository, ContextoDeSessao contextoDeSessao) {
        this.usuarioRepository = usuarioRepository;
        this.contextoDeSessao = contextoDeSessao;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith(request.getContextPath() + "/assets/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao != null && autenticacao.getPrincipal() instanceof UsuarioPrincipal retrato) {
            Usuario atual = usuarioRepository.findById(retrato.getId()).orElse(null);
            if (atual == null || !retrato.mesmaCredencial(atual)) {
                encerrarSessao(request);
            } else if (!retrato.mesmosDados(atual)) {
                contextoDeSessao.gravar(atual, request, response);
            }
        }
        chain.doFilter(request, response);
    }

    private void encerrarSessao(HttpServletRequest request) {
        HttpSession sessao = request.getSession(false);
        if (sessao != null) {
            sessao.invalidate();
        }
        SecurityContextHolder.clearContext();
    }
}
