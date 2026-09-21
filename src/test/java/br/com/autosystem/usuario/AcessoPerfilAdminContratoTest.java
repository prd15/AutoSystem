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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class AcessoPerfilAdminContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    FuncionarioRepository funcionarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    @BeforeEach
    void criarUsuarios() {
        salvarUsuario("Administrador", "admin@autosystem.com.br", Perfil.ADMIN);
        salvarUsuario("Gerente", "gerente@autosystem.com.br", Perfil.GERENTE);
    }

    @Test
    void gerente_criaAdmin_retorna403() throws Exception {
        MockHttpSession sessao = login("gerente@autosystem.com.br");
        long funcionarioId = salvarFuncionario("Novo Admin", "12345678910");

        mockMvc.perform(post("/api/funcionarios/{id}/acesso", funcionarioId)
                        .session(sessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(acesso("novo.admin@autosystem.com.br", "admin")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(
                        "Somente administradores podem criar contas com perfil de Administrador."));
    }

    @Test
    void gerente_criaGerente_retorna201() throws Exception {
        validarCriacao("gerente@autosystem.com.br", "Novo Gerente", "12345678911",
                "novo.gerente@autosystem.com.br", "gerente");
    }

    @Test
    void gerente_criaVendedor_retorna201() throws Exception {
        validarCriacao("gerente@autosystem.com.br", "Novo Vendedor", "12345678912",
                "novo.vendedor@autosystem.com.br", "vendedor");
    }

    @Test
    void admin_criaAdmin_retorna201() throws Exception {
        validarCriacao("admin@autosystem.com.br", "Segundo Admin", "12345678913",
                "segundo.admin@autosystem.com.br", "admin");
    }

    private void validarCriacao(String autor, String nome, String cpf, String email, String perfil) throws Exception {
        MockHttpSession sessao = login(autor);
        long funcionarioId = salvarFuncionario(nome, cpf);

        mockMvc.perform(post("/api/funcionarios/{id}/acesso", funcionarioId)
                        .session(sessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(acesso(email, perfil)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.perfil").value(perfil));
    }

    private void salvarUsuario(String nome, String email, Perfil perfil) {
        Usuario usuario = new Usuario();
        usuario.setNome(nome);
        usuario.setEmail(email);
        usuario.setSenha(passwordEncoder.encode("123456"));
        usuario.setPerfil(perfil);
        usuario.setAtivo(true);
        usuarioRepository.save(usuario);
    }

    private long salvarFuncionario(String nome, String cpf) {
        Funcionario funcionario = new Funcionario();
        funcionario.setNome(nome);
        funcionario.setCpf(cpf);
        funcionario.setTelefone("(34) 99999-1001");
        funcionario.setCargo(Cargo.VENDEDOR);
        funcionario.setComissao(BigDecimal.ZERO);
        funcionario.setStatus(StatusFuncionario.ATIVO);
        funcionario.setDataAdmissao(LocalDate.of(2025, 2, 10));
        return funcionarioRepository.save(funcionario).getId();
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"123456"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    private String acesso(String email, String perfil) {
        return """
                {"email":"%s","senha":"123456","perfil":"%s","ativo":true}
                """.formatted(email, perfil);
    }
}
