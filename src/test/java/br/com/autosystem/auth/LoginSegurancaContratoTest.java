package br.com.autosystem.auth;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// O login com o filtro de seguranca LIGADO: sessao nova, conta inativa que nao se revela sem a senha
// certa, freio contra adivinhacao de senha e os limites do corpo (o token CSRF novo esta no
// LoginCsrfContratoTest).
// O bloqueio por tentativas vive na memoria da aplicacao (compartilhada entre as classes de teste):
// cada teste que erra a senha usa um e-mail so dele.
@AutoConfigureMockMvc
class LoginSegurancaContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    FuncionarioRepository funcionarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    @BeforeEach
    void semear() {
        salvar("admin@autosystem.com.br", Perfil.ADMIN, true);
        salvar("inativo@autosystem.com.br", Perfil.VENDEDOR, false);
    }

    // ---- sessao e CSRF novos ----

    @Test
    void login_trocaOIdDaSessaoQueJaExistia() throws Exception {
        MockHttpSession sessaoAnterior = new MockHttpSession();
        String idAnterior = sessaoAnterior.getId();

        MockHttpSession depois = (MockHttpSession) entrar("admin@autosystem.com.br", SENHA, sessaoAnterior)
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();

        assertThat(depois.getId()).isNotEqualTo(idAnterior);
    }

    @Test
    void depoisDoLogin_aSessaoNovaFunciona() throws Exception {
        MockHttpSession sessao = (MockHttpSession) entrar("admin@autosystem.com.br", SENHA, new MockHttpSession())
                .andReturn().getRequest().getSession();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/auth/eu")
                        .session(sessao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@autosystem.com.br"));
    }

    // ---- conta inativa ----

    @Test
    void contaInativa_comSenhaErrada_respondeComoSenhaErrada() throws Exception {
        entrar("inativo@autosystem.com.br", "senha-errada", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.erro").value("E-mail ou senha incorretos."));
    }

    @Test
    void contaInativa_comSenhaCerta_dizQueEstaInativa() throws Exception {
        entrar("inativo@autosystem.com.br", SENHA, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value("Este usuário está inativo."));
    }

    // ---- freio contra adivinhacao ----

    @Test
    void cincoSenhasErradas_bloqueiamOLoginMesmoComASenhaCerta() throws Exception {
        String email = contaNova();
        for (int i = 0; i < 5; i++) {
            entrar(email, "errada-" + i, null).andExpect(status().isUnauthorized());
        }

        entrar(email, SENHA, null)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", matchesPattern("^(89\\d|900)$")))   // ~15 min
                .andExpect(jsonPath("$.erro").value(
                        "Muitas tentativas de login sem sucesso. Tente novamente em 15 minutos."));
    }

    @Test
    void emailInexistente_eBloqueadoIgual() throws Exception {
        String email = "ninguem-" + UUID.randomUUID() + "@autosystem.com.br";
        for (int i = 0; i < 5; i++) {
            entrar(email, "errada", null).andExpect(status().isUnauthorized());
        }

        entrar(email, "errada", null).andExpect(status().isTooManyRequests());
    }

    @Test
    void loginCerto_zeraAsFalhas() throws Exception {
        String email = contaNova();
        for (int i = 0; i < 4; i++) {
            entrar(email, "errada", null).andExpect(status().isUnauthorized());
        }
        entrar(email, SENHA, null).andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            entrar(email, "errada", null).andExpect(status().isUnauthorized());
        }

        entrar(email, SENHA, null).andExpect(status().isOk());
    }

    @Test
    void bloqueioDeUmEmail_naoAtingeOutro() throws Exception {
        String email = contaNova();
        for (int i = 0; i < 5; i++) {
            entrar(email, "errada", null);
        }

        entrar("admin@autosystem.com.br", SENHA, null).andExpect(status().isOk());
    }

    // ---- limites do corpo e da senha ----

    @Test
    void emailOuSenhaGrandesDemais_422() throws Exception {
        entrar("a".repeat(142) + "@x.com.br", SENHA, null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.email").value("O e-mail deve ter no máximo 150 caracteres"));
        entrar("admin@autosystem.com.br", "x".repeat(201), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.senha").value("A senha deve ter no máximo 200 caracteres"));
    }

    // Antes passava no @Size (40 caracteres), quebrava no BCrypt (80 bytes) e voltava 400 generico.
    @Test
    void senhaInicialComAcentoAcimaDe72Bytes_422NoCampoSenha() throws Exception {
        MockHttpSession admin = (MockHttpSession) entrar("admin@autosystem.com.br", SENHA, null)
                .andReturn().getRequest().getSession();
        long funcionario = salvarFuncionario();

        mockMvc.perform(post("/api/funcionarios/{id}/acesso", funcionario).session(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"novo@autosystem.com.br","senha":"%s","perfil":"vendedor"}"""
                                .formatted("ç".repeat(40))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.senha")
                        .value("A senha deve ter no máximo 72 caracteres (letras com acento contam como dois)."));
    }

    // ---- apoio ----

    private ResultActions entrar(String email, String senha, MockHttpSession sessao) throws Exception {
        var requisicao = post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credenciais(email, senha));
        return mockMvc.perform(sessao == null ? requisicao : requisicao.session(sessao));
    }

    private String credenciais(String email, String senha) {
        return """
                {"email":"%s","senha":"%s"}""".formatted(email, senha);
    }

    private String contaNova() {
        String email = "conta-" + UUID.randomUUID() + "@autosystem.com.br";
        salvar(email, Perfil.VENDEDOR, true);
        return email;
    }

    private void salvar(String email, Perfil perfil, boolean ativo) {
        Usuario u = new Usuario();
        u.setNome("Conta de teste");
        u.setEmail(email);
        u.setSenha(passwordEncoder.encode(SENHA));
        u.setPerfil(perfil);
        u.setAtivo(ativo);
        usuarioRepository.save(u);
    }

    private long salvarFuncionario() {
        Funcionario f = new Funcionario();
        f.setNome("Novo Funcionario");
        f.setCpf("24681357928");
        f.setTelefone("(34) 99999-1001");
        f.setCargo(Cargo.VENDEDOR);
        f.setComissao(BigDecimal.ONE);
        f.setStatus(StatusFuncionario.ATIVO);
        f.setDataAdmissao(LocalDate.of(2025, 2, 10));
        return funcionarioRepository.save(f).getId();
    }
}
