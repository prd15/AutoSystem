package br.com.autosystem.commons.handler;

import br.com.autosystem.auth.AuthController;
import br.com.autosystem.auth.AuthService;
import br.com.autosystem.auth.dto.LoginRequest;
import br.com.autosystem.commons.exception.CredenciaisInvalidasException;
import br.com.autosystem.commons.exception.ServicoIndisponivelException;
import br.com.autosystem.commons.security.ContextoDeSessao;
import br.com.autosystem.commons.security.TentativasDeLogin;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.transaction.CannotCreateTransactionException;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Banco fora do ar nao e "senha errada": o login devolvia 401 "E-mail ou senha incorretos." quando a
// consulta da conta falhava. Agora e 503, como qualquer falha de conexao com o banco.
class IndisponibilidadeTest {

    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final TentativasDeLogin tentativas =
            new TentativasDeLogin(5, Duration.ofMinutes(15), Duration.ofMinutes(15), Clock.systemUTC());
    private final AuthController controller = new AuthController(authenticationManager,
            mock(ContextoDeSessao.class), tentativas, mock(AuthService.class));

    @Test
    void login_falhaAoConsultarAConta_eIndisponibilidade_naoSenhaErrada() {
        when(authenticationManager.authenticate(any())).thenThrow(new InternalAuthenticationServiceException(
                "falha", new CannotGetJdbcConnectionException("sem conexao")));

        assertThatThrownBy(() -> controller.login(new LoginRequest("ana@x.com", "123456"),
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOf(ServicoIndisponivelException.class)
                .hasMessage("Não foi possível entrar agora. Tente novamente em instantes.");
    }

    @Test
    void login_senhaErrada_continua401() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("x"));

        assertThatThrownBy(() -> controller.login(new LoginRequest("ana@x.com", "errada"),
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOf(CredenciaisInvalidasException.class);
    }

    // Indisponibilidade nao conta como senha errada: nao pode bloquear o login de ninguem.
    @Test
    void login_indisponivel_naoContaComoTentativa() {
        when(authenticationManager.authenticate(any())).thenThrow(new InternalAuthenticationServiceException("falha"));

        for (int i = 0; i < 6; i++) {
            assertThatThrownBy(() -> controller.login(new LoginRequest("bia@x.com", "123456"),
                    new MockHttpServletRequest(), new MockHttpServletResponse()))
                    .isInstanceOf(ServicoIndisponivelException.class);
        }
    }

    @Test
    void handler_semConexaoComOBanco_503ComMensagemSemDetalheTecnico() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        var pd = handler.handleIndisponivel(new CannotGetJdbcConnectionException("Connection refused: localhost:5432"));
        assertThat(pd.getStatus()).isEqualTo(503);
        assertThat(pd.getProperties()).containsEntry("erro",
                "O sistema está temporariamente indisponível. Tente novamente em instantes.");

        assertThat(handler.handleIndisponivel(new CannotCreateTransactionException("x")).getStatus()).isEqualTo(503);
        assertThat(handler.handleIndisponivel(new ServicoIndisponivelException("Mensagem própria.", null))
                .getProperties()).containsEntry("erro", "Mensagem própria.");
    }
}
