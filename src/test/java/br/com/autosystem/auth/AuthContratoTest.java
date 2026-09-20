package br.com.autosystem.auth;

import br.com.autosystem.IntegracaoTest;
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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/auth com o filtro de seguranca LIGADO (login por sessao + CSRF).
@AutoConfigureMockMvc
class AuthContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    @BeforeEach
    void criarUsuarios() {
        salvar("Administrador", "admin@autosystem.com.br", Perfil.ADMIN, true);
        salvar("Inativo", "inativo@autosystem.com.br", Perfil.VENDEDOR, false);
    }

    private void salvar(String nome, String email, Perfil perfil, boolean ativo) {
        Usuario u = new Usuario();
        u.setNome(nome);
        u.setEmail(email);
        u.setSenha(passwordEncoder.encode("123456"));
        u.setPerfil(perfil);
        u.setAtivo(ativo);
        usuarioRepository.save(u);
    }

    private String login(String email, String senha) {
        return """
                {"email":"%s","senha":"%s"}""".formatted(email, senha);
    }

    @Test
    void login_comCredenciaisValidas_criaSessao_eDevolveUsuario() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin@autosystem.com.br", "123456")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@autosystem.com.br"))
                .andExpect(jsonPath("$.perfil").value("admin"))
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.funcionario_id").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.funcionario").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void login_emailDiferenteEmMaiusculas_funciona() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login("  ADMIN@AutoSystem.com.br ", "123456")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@autosystem.com.br"));
    }

    @Test
    void login_senhaErrada_retorna401() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin@autosystem.com.br", "errada")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.erro").value("E-mail ou senha incorretos."));
    }

    @Test
    void login_usuarioInexistente_retorna401() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login("naoexiste@autosystem.com.br", "123456")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.erro").value("E-mail ou senha incorretos."));
    }

    @Test
    void login_usuarioInativo_retorna403() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login("inativo@autosystem.com.br", "123456")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value("Este usuário está inativo."));
    }

    @Test
    void eu_semSessao_retorna401() throws Exception {
        mockMvc.perform(get("/api/auth/eu"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void eu_comSessao_devolveUsuarioLogado() throws Exception {
        MockHttpSession sessao = (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin@autosystem.com.br", "123456")))
                .andReturn().getRequest().getSession();

        mockMvc.perform(get("/api/auth/eu").session(sessao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@autosystem.com.br"))
                .andExpect(jsonPath("$.perfil").value("admin"));
    }

    @Test
    void logout_retorna204() throws Exception {
        MockHttpSession sessao = (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin@autosystem.com.br", "123456")))
                .andReturn().getRequest().getSession();

        mockMvc.perform(post("/api/auth/logout").session(sessao).with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test
    void conta_atualizaNomeEEmail() throws Exception {
        MockHttpSession sessao = (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin@autosystem.com.br", "123456")))
                .andReturn().getRequest().getSession();

        mockMvc.perform(put("/api/auth/conta").session(sessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Admin Novo","email":"novo@autosystem.com.br"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Admin Novo"))
                .andExpect(jsonPath("$.email").value("novo@autosystem.com.br"));
    }

    @Test
    void senha_comSenhaAtualErrada_retorna422() throws Exception {
        MockHttpSession sessao = (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin@autosystem.com.br", "123456")))
                .andReturn().getRequest().getSession();

        mockMvc.perform(put("/api/auth/senha").session(sessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"senha_atual":"errada","nova_senha":"novaSenha1"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.senha_atual").value("A senha atual está incorreta."));
    }

    @Test
    void senha_troca_comSucesso_retorna204() throws Exception {
        MockHttpSession sessao = (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login("admin@autosystem.com.br", "123456")))
                .andReturn().getRequest().getSession();

        mockMvc.perform(put("/api/auth/senha").session(sessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"senha_atual":"123456","nova_senha":"novaSenha1"}"""))
                .andExpect(status().isNoContent());
    }
}
