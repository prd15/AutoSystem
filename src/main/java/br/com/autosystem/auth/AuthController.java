package br.com.autosystem.auth;

import br.com.autosystem.auth.dto.ContaRequest;
import br.com.autosystem.auth.dto.LoginRequest;
import br.com.autosystem.auth.dto.SenhaRequest;
import br.com.autosystem.auth.dto.UsuarioLogadoResponse;
import br.com.autosystem.commons.exception.CredenciaisInvalidasException;
import br.com.autosystem.commons.exception.ServicoIndisponivelException;
import br.com.autosystem.commons.exception.UsuarioInativoException;
import br.com.autosystem.commons.security.ContextoDeSessao;
import br.com.autosystem.commons.security.TentativasDeLogin;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

// Autenticacao por sessao (card B3). O login cria a sessao e grava o SecurityContext; as demais
// rotas exigem sessao valida (ver SegurancaConfig). Mensagens em linguagem natural (docs/contrato-de-api.md).
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final ContextoDeSessao contextoDeSessao;
    private final TentativasDeLogin tentativasDeLogin;
    private final AuthService authService;

    public AuthController(AuthenticationManager authenticationManager,
                          ContextoDeSessao contextoDeSessao,
                          TentativasDeLogin tentativasDeLogin,
                          AuthService authService) {
        this.authenticationManager = authenticationManager;
        this.contextoDeSessao = contextoDeSessao;
        this.tentativasDeLogin = tentativasDeLogin;
        this.authService = authService;
    }

    @PostMapping("/login")
    public UsuarioLogadoResponse login(@Valid @RequestBody LoginRequest req,
                                       HttpServletRequest request, HttpServletResponse response) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        tentativasDeLogin.exigirLiberado(email);
        Authentication auth;
        try {
            auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, req.senha()));
        } catch (DisabledException e) {
            // So chega aqui com a senha certa (AutenticacaoConfig): conta inativa sem a senha e 401.
            throw new UsuarioInativoException("Este usuário está inativo.");
        } catch (InternalAuthenticationServiceException e) {
            // Falha ao consultar a conta (banco fora do ar), e nao senha errada.
            throw new ServicoIndisponivelException("Não foi possível entrar agora. Tente novamente em instantes.", e);
        } catch (AuthenticationException e) {
            // Mesma mensagem para e-mail inexistente e senha errada (nao revela se o e-mail existe).
            tentativasDeLogin.registrarFalha(email);
            throw new CredenciaisInvalidasException("E-mail ou senha incorretos.");
        }
        tentativasDeLogin.registrarSucesso(email);

        // Sessao com ID e token CSRF novos, e o usuario gravado nela (proximas requisicoes usam o
        // cookie JSESSIONID).
        contextoDeSessao.iniciar(auth, request, response);

        UsuarioPrincipal principal = (UsuarioPrincipal) auth.getPrincipal();
        return authService.usuarioLogado(principal.getId());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }

    @GetMapping("/eu")
    public UsuarioLogadoResponse eu(@AuthenticationPrincipal UsuarioPrincipal principal) {
        return authService.usuarioLogado(principal.getId());
    }

    @PutMapping("/conta")
    public UsuarioLogadoResponse conta(@AuthenticationPrincipal UsuarioPrincipal principal,
                                       @Valid @RequestBody ContaRequest req) {
        return authService.atualizarConta(principal.getId(), req);
    }

    @PutMapping("/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void senha(@AuthenticationPrincipal UsuarioPrincipal principal,
                      @Valid @RequestBody SenhaRequest req,
                      HttpServletRequest request, HttpServletResponse response) {
        // Esta sessao segue valendo com a senha nova; as outras do mesmo usuario, abertas com a
        // senha antiga, caem na proxima requisicao (RevalidacaoDeSessaoFilter).
        contextoDeSessao.gravar(authService.alterarSenha(principal.getId(), req), request, response);
    }
}
