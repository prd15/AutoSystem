package br.com.autosystem.funcionario;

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
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// "Conta administrativa protegida" valendo na API, e nao so na tela: para quem nao e admin, o e-mail
// de login das contas de administrador vem nulo, e o cadastro do funcionario dono de uma conta de
// administrador nao e alterado. Com o filtro de seguranca LIGADO.
@AutoConfigureMockMvc
class ContaAdministrativaProtegidaContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    FuncionarioRepository funcionarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    long diretor;    // funcionario com conta de administrador
    long vendedor;

    @BeforeEach
    void semear() {
        salvarUsuario("admin@autosystem.com.br", Perfil.ADMIN, null);
        diretor = salvarFuncionario("Diretor Geral", "24681357928", Cargo.ADMINISTRATIVO);
        salvarUsuario("diretor@autosystem.com.br", Perfil.ADMIN, diretor);
        long gerente = salvarFuncionario("Gerente Geral", "23456789092", Cargo.GERENTE);
        salvarUsuario("gerente@autosystem.com.br", Perfil.GERENTE, gerente);
        vendedor = salvarFuncionario("Patrícia Gomes", "34567890175", Cargo.VENDEDOR);
        salvarUsuario("patricia@autosystem.com.br", Perfil.VENDEDOR, vendedor);
    }

    @Test
    void gerente_listaSemOEmailDeLoginDasContasDeAdministrador() throws Exception {
        mockMvc.perform(get("/api/funcionarios").session(login("gerente@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].acesso.email".formatted(diretor)).value(contains(nullValue())))
                .andExpect(jsonPath("$[?(@.id == %d)].acesso.perfil".formatted(diretor)).value("admin"))
                .andExpect(jsonPath("$[?(@.id == %d)].acesso.ativo".formatted(diretor)).value(true))
                .andExpect(jsonPath("$[?(@.id == %d)].acesso.email".formatted(vendedor))
                        .value("patricia@autosystem.com.br"));
    }

    @Test
    void admin_listaComOEmailDeTodasAsContas() throws Exception {
        mockMvc.perform(get("/api/funcionarios").session(login("admin@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].acesso.email".formatted(diretor))
                        .value("diretor@autosystem.com.br"));
    }

    @Test
    void gerente_naoAlteraOCadastroDoFuncionarioComContaDeAdministrador_403() throws Exception {
        atualizar("gerente@autosystem.com.br", diretor, "Diretor Renomeado", "24681357928", "administrativo")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(
                        "Somente administradores podem alterar o cadastro de funcionários com acesso de Administrador."));

        assertThat(funcionarioRepository.findById(diretor).orElseThrow().getNome()).isEqualTo("Diretor Geral");
    }

    @Test
    void admin_alteraOCadastroDoFuncionarioComContaDeAdministrador_200() throws Exception {
        atualizar("admin@autosystem.com.br", diretor, "Diretor Renomeado", "24681357928", "administrativo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Diretor Renomeado"));
    }

    @Test
    void gerente_continuaAlterandoOsDemaisFuncionarios_200() throws Exception {
        atualizar("gerente@autosystem.com.br", vendedor, "Patrícia Gomes Silva", "34567890175", "vendedor")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Patrícia Gomes Silva"));
    }

    // ---- apoio ----

    private ResultActions atualizar(String quem, long funcionarioId, String nome, String cpf, String cargo)
            throws Exception {
        return mockMvc.perform(put("/api/funcionarios/{id}", funcionarioId).session(login(quem)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nome":"%s","cpf":"%s","telefone":"(34) 99999-1001","cargo":"%s","comissao":1.50,
                         "status":"ativo","data_admissao":"2025-02-10"}""".formatted(nome, cpf, cargo)));
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"%s"}""".formatted(email, SENHA)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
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

    private long salvarFuncionario(String nome, String cpf, Cargo cargo) {
        Funcionario funcionario = new Funcionario();
        funcionario.setNome(nome);
        funcionario.setCpf(cpf);
        funcionario.setTelefone("(34) 99999-1001");
        funcionario.setCargo(cargo);
        funcionario.setComissao(BigDecimal.ZERO);
        funcionario.setStatus(StatusFuncionario.ATIVO);
        funcionario.setDataAdmissao(LocalDate.of(2025, 2, 10));
        return funcionarioRepository.save(funcionario).getId();
    }
}
