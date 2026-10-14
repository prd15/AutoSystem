package br.com.autosystem.auth;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Token CSRF de verdade (cookie XSRF-TOKEN + cabecalho X-XSRF-TOKEN), sem o csrf() do Spring
// Security Test: aquele utilitario troca o repositorio de token do filtro no contexto que ele usa, e
// por isso esta classe sobe um contexto so dela (a propriedade abaixo so serve para separa-lo).
@AutoConfigureMockMvc
@TestPropertySource(properties = "autosystem.teste.contexto=csrf-real")
class LoginCsrfContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    @BeforeEach
    void semear() {
        Usuario u = new Usuario();
        u.setNome("Administrador");
        u.setEmail("admin@autosystem.com.br");
        u.setSenha(passwordEncoder.encode(SENHA));
        u.setPerfil(Perfil.ADMIN);
        u.setAtivo(true);
        usuarioRepository.save(u);
    }

    private MvcResult entrarComTokenAntigo() throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .cookie(new Cookie("XSRF-TOKEN", "token-de-antes-do-login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@autosystem.com.br","senha":"%s"}""".formatted(SENHA)))
                .andExpect(status().isOk())
                .andReturn();
    }

    // O ultimo Set-Cookie do XSRF-TOKEN e o que o browser guarda.
    private static String tokenFinal(MvcResult resultado) {
        Cookie[] tokens = Arrays.stream(resultado.getResponse().getCookies())
                .filter(c -> c.getName().equals("XSRF-TOKEN")).toArray(Cookie[]::new);
        assertThat(tokens).isNotEmpty();
        return tokens[tokens.length - 1].getValue();
    }

    @Test
    void login_trocaOTokenCsrfQueOBrowserJaTinha() throws Exception {
        assertThat(tokenFinal(entrarComTokenAntigo())).isNotBlank().isNotEqualTo("token-de-antes-do-login");
    }

    // O token novo ja sai na resposta do login: a primeira escrita depois dele passa sem um GET no meio.
    @Test
    void primeiraEscritaDepoisDoLogin_comOTokenNovo_passa() throws Exception {
        MvcResult login = entrarComTokenAntigo();
        String token = tokenFinal(login);

        mockMvc.perform(put("/api/auth/conta").session((MockHttpSession) login.getRequest().getSession())
                        .cookie(new Cookie("XSRF-TOKEN", token))
                        .header("X-XSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Administrador","email":"admin@autosystem.com.br"}"""))
                .andExpect(status().isOk());
    }

    @Test
    void escritaSemOToken_continuaRecusada() throws Exception {
        MvcResult login = entrarComTokenAntigo();

        mockMvc.perform(put("/api/auth/conta").session((MockHttpSession) login.getRequest().getSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Administrador","email":"admin@autosystem.com.br"}"""))
                .andExpect(status().isForbidden());
    }
}
