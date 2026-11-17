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
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de PUT /api/funcionarios/{id}/acesso e /acesso/senha, com o filtro de seguranca LIGADO:
// quem pode gerenciar a conta de quem, o que a rota recusa e o que fica gravado.
@AutoConfigureMockMvc
class AcessoGerenciamentoContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    FuncionarioRepository funcionarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    long funcionarioGerente;
    long funcionarioVendedor;
    long funcionarioDiretor;   // funcionario cuja conta tem perfil de administrador
    long funcionarioSemConta;

    @BeforeEach
    void semear() {
        salvarUsuario("admin@autosystem.com.br", Perfil.ADMIN, null);
        funcionarioGerente = salvarFuncionario("Gerente Geral", "11111111111", Cargo.GERENTE);
        salvarUsuario("gerente@autosystem.com.br", Perfil.GERENTE, funcionarioGerente);
        funcionarioVendedor = salvarFuncionario("Patrícia Gomes", "22222222222", Cargo.VENDEDOR);
        salvarUsuario("patricia@autosystem.com.br", Perfil.VENDEDOR, funcionarioVendedor);
        funcionarioDiretor = salvarFuncionario("Diretor", "33333333333", Cargo.ADMINISTRATIVO);
        salvarUsuario("diretor@autosystem.com.br", Perfil.ADMIN, funcionarioDiretor);
        funcionarioSemConta = salvarFuncionario("Sem Conta", "44444444444", Cargo.VENDEDOR);
    }

    // ---- editar a conta ----

    @Test
    void admin_editaEmailPerfilESituacao_200_eListagemReflete() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br", SENHA);

        atualizar(admin, funcionarioVendedor, "Patricia.Gomes@AutoSystem.com.br", "gerente", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("patricia.gomes@autosystem.com.br"))
                .andExpect(jsonPath("$.perfil").value("gerente"))
                .andExpect(jsonPath("$.ativo").value(false))
                .andExpect(jsonPath("$.senha").doesNotExist());

        mockMvc.perform(get("/api/funcionarios").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].acesso.email".formatted(funcionarioVendedor))
                        .value("patricia.gomes@autosystem.com.br"))
                .andExpect(jsonPath("$[?(@.id == %d)].acesso.ativo".formatted(funcionarioVendedor)).value(false));
    }

    @Test
    void gerente_editaContaDeVendedor_200() throws Exception {
        atualizar(login("gerente@autosystem.com.br", SENHA), funcionarioVendedor,
                "patricia@autosystem.com.br", "vendedor", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    void editar_naoMexeNaSenha() throws Exception {
        atualizar(login("admin@autosystem.com.br", SENHA), funcionarioVendedor,
                "patricia@autosystem.com.br", "gerente", true)
                .andExpect(status().isOk());

        login("patricia@autosystem.com.br", SENHA);
    }

    @Test
    void semLogin_401_eVendedor_403() throws Exception {
        mockMvc.perform(put("/api/funcionarios/{id}/acesso", funcionarioVendedor).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("patricia@autosystem.com.br", "vendedor", true)))
                .andExpect(status().isUnauthorized());

        MockHttpSession vendedor = login("patricia@autosystem.com.br", SENHA);
        atualizar(vendedor, funcionarioSemConta, "x@autosystem.com.br", "vendedor", true)
                .andExpect(status().isForbidden());
        redefinir(vendedor, funcionarioGerente, "outra-senha")
                .andExpect(status().isForbidden());
    }

    @Test
    void semTokenCsrf_403() throws Exception {
        mockMvc.perform(put("/api/funcionarios/{id}/acesso", funcionarioVendedor)
                        .session(login("admin@autosystem.com.br", SENHA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("patricia@autosystem.com.br", "vendedor", false)))
                .andExpect(status().isForbidden());

        assertThat(conta("patricia@autosystem.com.br").getAtivo()).isTrue();
    }

    @Test
    void funcionarioInexistente_404() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br", SENHA);

        atualizar(admin, 99999, "x@autosystem.com.br", "vendedor", true)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Funcionário não encontrado."));
        redefinir(admin, 99999, "outra-senha")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Funcionário não encontrado."));
    }

    @Test
    void funcionarioSemConta_404() throws Exception {
        MockHttpSession admin = login("admin@autosystem.com.br", SENHA);

        atualizar(admin, funcionarioSemConta, "x@autosystem.com.br", "vendedor", true)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Este funcionário ainda não possui acesso ao sistema."));
        redefinir(admin, funcionarioSemConta, "outra-senha")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Este funcionário ainda não possui acesso ao sistema."));
    }

    @Test
    void emailDeOutraConta_409_noCampoEmail() throws Exception {
        atualizar(login("admin@autosystem.com.br", SENHA), funcionarioVendedor,
                "GERENTE@autosystem.com.br", "vendedor", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.email").value("Este e-mail já está sendo utilizado por outro usuário."));

        assertThat(conta("patricia@autosystem.com.br")).isNotNull();
    }

    @Test
    void gerente_naoGerenciaContaDeAdministrador_403() throws Exception {
        MockHttpSession gerente = login("gerente@autosystem.com.br", SENHA);
        String mensagem = "Somente administradores podem gerenciar contas com perfil de Administrador.";

        atualizar(gerente, funcionarioDiretor, "diretor@autosystem.com.br", "vendedor", false)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(mensagem));
        redefinir(gerente, funcionarioDiretor, "outra-senha")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(mensagem));

        Usuario diretor = conta("diretor@autosystem.com.br");
        assertThat(diretor.getPerfil()).isEqualTo(Perfil.ADMIN);
        assertThat(diretor.getAtivo()).isTrue();
        assertThat(passwordEncoder.matches(SENHA, diretor.getSenha())).isTrue();
    }

    @Test
    void gerente_naoAtribuiPerfilDeAdministrador_403() throws Exception {
        atualizar(login("gerente@autosystem.com.br", SENHA), funcionarioVendedor,
                "patricia@autosystem.com.br", "admin", true)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value("Somente administradores podem atribuir o perfil de Administrador."));

        assertThat(conta("patricia@autosystem.com.br").getPerfil()).isEqualTo(Perfil.VENDEDOR);
    }

    @Test
    void admin_gerenciaContaDeOutroAdministrador_200() throws Exception {
        atualizar(login("admin@autosystem.com.br", SENHA), funcionarioDiretor,
                "diretor@autosystem.com.br", "gerente", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value("gerente"));
    }

    @Test
    void propriaConta_naoDesativaNemTrocaOPerfil_409() throws Exception {
        MockHttpSession gerente = login("gerente@autosystem.com.br", SENHA);

        atualizar(gerente, funcionarioGerente, "gerente@autosystem.com.br", "gerente", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.ativo").value("Você não pode desativar o próprio acesso."));
        atualizar(gerente, funcionarioGerente, "gerente@autosystem.com.br", "vendedor", true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.perfil").value("Você não pode alterar o próprio perfil."));

        Usuario conta = conta("gerente@autosystem.com.br");
        assertThat(conta.getAtivo()).isTrue();
        assertThat(conta.getPerfil()).isEqualTo(Perfil.GERENTE);
    }

    @Test
    void camposObrigatorios_422_comChavesEmSnakeCase() throws Exception {
        mockMvc.perform(put("/api/funcionarios/{id}/acesso", funcionarioVendedor)
                        .session(login("admin@autosystem.com.br", SENHA)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.email").value("Informe o e-mail de acesso."))
                .andExpect(jsonPath("$.campos.perfil").value("Informe o perfil de acesso."))
                .andExpect(jsonPath("$.campos.ativo").value("Informe se o acesso está ativo."));
    }

    @Test
    void perfilForaDaLista_422_noCampoPerfil() throws Exception {
        atualizar(login("admin@autosystem.com.br", SENHA), funcionarioVendedor,
                "patricia@autosystem.com.br", "diretor", true)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.perfil").value("Valor inválido. Valores aceitos: admin, gerente, vendedor."));
    }

    // ---- redefinir a senha ----

    @Test
    void redefinirSenha_204_aNovaEntraEAAntigaNao() throws Exception {
        redefinir(login("gerente@autosystem.com.br", SENHA), funcionarioVendedor, "senha-nova-1")
                .andExpect(status().isNoContent());

        login("patricia@autosystem.com.br", "senha-nova-1");
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais("patricia@autosystem.com.br", SENHA)))
                .andExpect(status().isUnauthorized());
        assertThat(conta("patricia@autosystem.com.br").getSenha()).startsWith("$2");   // hash BCrypt
    }

    @Test
    void redefinirSenha_curta_422_noCampoNovaSenha() throws Exception {
        redefinir(login("admin@autosystem.com.br", SENHA), funcionarioVendedor, "12345")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.nova_senha").value("A nova senha deve ter pelo menos 6 caracteres."));

        login("patricia@autosystem.com.br", SENHA);
    }

    @Test
    void redefinirSenha_daPropriaConta_409() throws Exception {
        redefinir(login("gerente@autosystem.com.br", SENHA), funcionarioGerente, "senha-nova-1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value(
                        "Para trocar a própria senha, use a opção de alterar senha da sua conta."));

        login("gerente@autosystem.com.br", SENHA);
    }

    // ---- apoio ----

    private ResultActions atualizar(MockHttpSession sessao, long funcionarioId, String email, String perfil,
                                    boolean ativo) throws Exception {
        return mockMvc.perform(put("/api/funcionarios/{id}/acesso", funcionarioId)
                .session(sessao).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo(email, perfil, ativo)));
    }

    private ResultActions redefinir(MockHttpSession sessao, long funcionarioId, String novaSenha) throws Exception {
        return mockMvc.perform(put("/api/funcionarios/{id}/acesso/senha", funcionarioId)
                .session(sessao).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nova_senha":"%s"}""".formatted(novaSenha)));
    }

    private String corpo(String email, String perfil, boolean ativo) {
        return """
                {"email":"%s","perfil":"%s","ativo":%s}""".formatted(email, perfil, ativo);
    }

    private String credenciais(String email, String senha) {
        return """
                {"email":"%s","senha":"%s"}""".formatted(email, senha);
    }

    private MockHttpSession login(String email, String senha) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais(email, senha)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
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
