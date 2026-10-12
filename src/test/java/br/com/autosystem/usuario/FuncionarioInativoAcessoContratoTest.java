package br.com.autosystem.usuario;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Funcionario inativo x acesso (FUN-04) e e-mail de acesso x e-mail cadastral (FUN-03), com o filtro de
// seguranca LIGADO: o que a API faz ao inativar/reativar o funcionario e o que ela recusa.
@AutoConfigureMockMvc
class FuncionarioInativoAcessoContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    FuncionarioRepository funcionarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    long funcionarioAdmin;
    long funcionarioGerente;
    long funcionarioVendedor;
    long funcionarioSemConta;

    @BeforeEach
    void semear() {
        funcionarioAdmin = salvarFuncionario("Diretor Geral", "11111111111", Cargo.ADMINISTRATIVO, "diretor@empresa.com");
        salvarUsuario("admin@autosystem.com.br", Perfil.ADMIN, funcionarioAdmin);
        funcionarioGerente = salvarFuncionario("Gerente Geral", "22222222222", Cargo.GERENTE, "gerente@empresa.com");
        salvarUsuario("gerente@autosystem.com.br", Perfil.GERENTE, funcionarioGerente);
        funcionarioVendedor = salvarFuncionario("Patrícia Gomes", "33333333333", Cargo.VENDEDOR, "patricia@empresa.com");
        salvarUsuario("patricia@autosystem.com.br", Perfil.VENDEDOR, funcionarioVendedor);
        funcionarioSemConta = salvarFuncionario("Sem Conta", "44444444444", Cargo.VENDEDOR, "semconta@empresa.com");
    }

    // ---- FUN-04: inativar o funcionario bloqueia o login ----

    @Test
    void inativarFuncionario_desativaOAcesso_sessaoAbertaCai_eLoginEhRecusado() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");
        MockHttpSession patricia = login("patricia@autosystem.com.br");

        editar(admin, funcionarioVendedor, "Patrícia Gomes", "33333333333", "patricia@empresa.com", "inativo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("inativo"))
                .andExpect(jsonPath("$.acesso.ativo").value(false));

        assertThat(conta("patricia@autosystem.com.br").getAtivo()).isFalse();
        mockMvc.perform(get("/api/auth/eu").session(patricia)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais("patricia@autosystem.com.br")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value("Este usuário está inativo."));
    }

    @Test
    void reativarFuncionario_naoReativaOAcesso() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");
        editar(admin, funcionarioVendedor, "Patrícia Gomes", "33333333333", "patricia@empresa.com", "inativo")
                .andExpect(status().isOk());

        editar(admin, funcionarioVendedor, "Patrícia Gomes", "33333333333", "patricia@empresa.com", "ativo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ativo"))
                .andExpect(jsonPath("$.acesso.ativo").value(false));

        assertThat(conta("patricia@autosystem.com.br").getAtivo()).isFalse();
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais("patricia@autosystem.com.br")))
                .andExpect(status().isForbidden());
    }

    @Test
    void reativarOFuncionario_eDepoisOAcesso_devolveOLogin() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");
        editar(admin, funcionarioVendedor, "Patrícia Gomes", "33333333333", "patricia@empresa.com", "inativo");
        editar(admin, funcionarioVendedor, "Patrícia Gomes", "33333333333", "patricia@empresa.com", "ativo");

        acesso(admin, funcionarioVendedor, "patricia@autosystem.com.br", "vendedor", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(true));

        login("patricia@autosystem.com.br");
    }

    @Test
    void ativarOAcessoDeFuncionarioInativo_409NoCampoAtivo() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");
        editar(admin, funcionarioVendedor, "Patrícia Gomes", "33333333333", "patricia@empresa.com", "inativo");

        acesso(admin, funcionarioVendedor, "patricia@autosystem.com.br", "vendedor", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.ativo")
                        .value("Este funcionário está inativo. Reative o funcionário antes de ativar o acesso."));
        assertThat(conta("patricia@autosystem.com.br").getAtivo()).isFalse();
    }

    @Test
    void criarAcessoAtivoParaFuncionarioInativo_409_masInativoPassa() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");
        editar(admin, funcionarioSemConta, "Sem Conta", "44444444444", "semconta@empresa.com", "inativo")
                .andExpect(status().isOk());

        criarAcesso(admin, funcionarioSemConta, "semconta@autosystem.com.br", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.ativo").exists());
        criarAcesso(admin, funcionarioSemConta, "semconta@autosystem.com.br", false)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    void inativarOProprioFuncionario_409NoCampoStatus_eNadaMuda() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");

        editar(admin, funcionarioAdmin, "Diretor Geral", "11111111111", "diretor@empresa.com", "inativo")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.status")
                        .value("Você não pode inativar o próprio funcionário: isso bloquearia o seu acesso."));

        assertThat(conta("admin@autosystem.com.br").getAtivo()).isTrue();
        assertThat(funcionarioRepository.findById(funcionarioAdmin).orElseThrow().getStatus())
                .isEqualTo(StatusFuncionario.ATIVO);
    }

    @Test
    void gerenteNaoInativaFuncionarioComAcessoDeAdministrador_403() throws Exception {
        MockHttpSession gerente = login("gerente@autosystem.com.br");

        editar(gerente, funcionarioAdmin, "Diretor Geral", "11111111111", "diretor@empresa.com", "inativo")
                .andExpect(status().isForbidden());

        assertThat(conta("admin@autosystem.com.br").getAtivo()).isTrue();
    }

    @Test
    void inativarFuncionarioSemConta_segueFuncionando() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");

        editar(admin, funcionarioSemConta, "Sem Conta", "44444444444", "semconta@empresa.com", "inativo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acesso").doesNotExist());
    }

    @Test
    void migracaoV14_desativaOAcessoDeQuemJaEstavaInativo() throws Exception {
        jdbc.update("UPDATE funcionarios SET status = 'inativo' WHERE id = ?", funcionarioVendedor);
        assertThat(conta("patricia@autosystem.com.br").getAtivo()).isTrue();

        String sql = new String(new ClassPathResource("db/migration/V14__acesso_de_funcionario_inativo.sql")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        jdbc.execute(sql);

        assertThat(conta("patricia@autosystem.com.br").getAtivo()).isFalse();
        assertThat(conta("gerente@autosystem.com.br").getAtivo()).isTrue();
    }

    // ---- FUN-03: e-mail de acesso x e-mail cadastral ----

    @Test
    void emailDeAcesso_igualAoCadastralDeOutroFuncionario_409NoCampoEmail() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");

        acesso(admin, funcionarioVendedor, "gerente@empresa.com", "vendedor", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.email").value("Este e-mail é o e-mail cadastral de outro funcionário."));
        criarAcesso(admin, funcionarioSemConta, "gerente@empresa.com", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.email").value("Este e-mail é o e-mail cadastral de outro funcionário."));
    }

    @Test
    void emailDeAcesso_igualAoCadastralDoProprioFuncionario_passa() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");

        acesso(admin, funcionarioVendedor, "patricia@empresa.com", "vendedor", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("patricia@empresa.com"));
    }

    @Test
    void emailCadastral_igualAoAcessoDeOutraPessoa_409NoCampoEmail_noPostENoPut() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");

        editar(admin, funcionarioSemConta, "Sem Conta", "44444444444", "patricia@autosystem.com.br", "ativo")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.email").value("Este e-mail já é o acesso de outra pessoa."));
        mockMvc.perform(post("/api/funcionarios").session(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoFuncionario("Novo Nome", "529.982.247-25", "gerente@autosystem.com.br", "ativo")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.email").value("Este e-mail já é o acesso de outra pessoa."));
    }

    @Test
    void emailCadastral_igualAoProprioAcesso_passa() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br");

        editar(admin, funcionarioVendedor, "Patrícia Gomes", "33333333333", "patricia@autosystem.com.br", "ativo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("patricia@autosystem.com.br"));
    }

    // ---- apoio ----

    private ResultActions editar(MockHttpSession sessao, long id, String nome, String cpf, String email, String status)
            throws Exception {
        return mockMvc.perform(put("/api/funcionarios/{id}", id).session(sessao).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpoFuncionario(nome, cpf, email, status)));
    }

    private ResultActions acesso(MockHttpSession sessao, long id, String email, String perfil, boolean ativo)
            throws Exception {
        return mockMvc.perform(put("/api/funcionarios/{id}/acesso", id).session(sessao).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","perfil":"%s","ativo":%s}""".formatted(email, perfil, ativo)));
    }

    private ResultActions criarAcesso(MockHttpSession sessao, long id, String email, boolean ativo) throws Exception {
        return mockMvc.perform(post("/api/funcionarios/{id}/acesso", id).session(sessao).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","senha":"%s","perfil":"vendedor","ativo":%s}""".formatted(email, SENHA, ativo)));
    }

    private String corpoFuncionario(String nome, String cpf, String email, String status) {
        return """
                {"nome":"%s","cpf":"%s","telefone":"(34) 99999-1001","email":"%s",
                 "cargo":"vendedor","comissao":1.50,"status":"%s","data_admissao":"2025-02-10"}
                """.formatted(nome, cpf, email, status);
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    private String credenciais(String email) {
        return """
                {"email":"%s","senha":"%s"}""".formatted(email, SENHA);
    }

    private Usuario conta(String email) {
        return usuarioRepository.findByEmail(email).orElseThrow();
    }

    private void salvarUsuario(String email, Perfil perfil, Long funcionarioId) {
        Usuario usuario = new Usuario();
        usuario.setNome(email);
        usuario.setEmail(email);
        usuario.setSenha(passwordEncoder.encode(SENHA));
        usuario.setPerfil(perfil);
        usuario.setAtivo(true);
        usuario.setFuncionarioId(funcionarioId);
        usuarioRepository.save(usuario);
    }

    private long salvarFuncionario(String nome, String cpf, Cargo cargo, String email) {
        Funcionario funcionario = new Funcionario();
        funcionario.setNome(nome);
        funcionario.setCpf(cpf);
        funcionario.setTelefone("(34) 99999-1001");
        funcionario.setEmail(email);
        funcionario.setCargo(cargo);
        funcionario.setComissao(BigDecimal.ZERO);
        funcionario.setStatus(StatusFuncionario.ATIVO);
        funcionario.setDataAdmissao(LocalDate.of(2025, 2, 10));
        return funcionarioRepository.save(funcionario).getId();
    }
}
