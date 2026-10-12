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

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// O gerenciamento de acesso vale para quem JA esta logado: a sessao aberta e conferida com o banco a
// cada requisicao (RevalidacaoDeSessaoFilter). Cada teste abre a sessao antes da mudanca.
@AutoConfigureMockMvc
class RevalidacaoDeSessaoContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    FuncionarioRepository funcionarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    long funcionarioVendedor;
    long funcionarioGerente;

    @BeforeEach
    void semear() {
        salvarUsuario("admin@autosystem.com.br", Perfil.ADMIN, null);
        funcionarioVendedor = salvarFuncionario("Patrícia Gomes", "22222222222", Cargo.VENDEDOR);
        salvarUsuario("patricia@autosystem.com.br", Perfil.VENDEDOR, funcionarioVendedor);
        funcionarioGerente = salvarFuncionario("Gerente Geral", "11111111111", Cargo.GERENTE);
        salvarUsuario("gerente@autosystem.com.br", Perfil.GERENTE, funcionarioGerente);
    }

    @Test
    void contaDesativada_perdeASessaoAberta_eNaoLogaMais() throws Exception {
        MockHttpSession vendedor = login("patricia@autosystem.com.br", SENHA);
        mockMvc.perform(get("/api/vendas").session(vendedor)).andExpect(status().isOk());

        atualizarAcesso(funcionarioVendedor, "patricia@autosystem.com.br", "vendedor", false);

        mockMvc.perform(get("/api/vendas").session(vendedor))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.erro").value("Autenticação necessária."));
        assertThat(vendedor.isInvalid()).isTrue();
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credenciais("patricia@autosystem.com.br", SENHA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value("Este usuário está inativo."));
    }

    @Test
    void contaReativada_voltaAEntrar() throws Exception {
        atualizarAcesso(funcionarioVendedor, "patricia@autosystem.com.br", "vendedor", false);
        atualizarAcesso(funcionarioVendedor, "patricia@autosystem.com.br", "vendedor", true);

        mockMvc.perform(get("/api/vendas").session(login("patricia@autosystem.com.br", SENHA)))
                .andExpect(status().isOk());
    }

    @Test
    void perfilPromovido_valeSemNovoLogin() throws Exception {
        MockHttpSession vendedor = login("patricia@autosystem.com.br", SENHA);
        mockMvc.perform(get("/api/funcionarios").session(vendedor)).andExpect(status().isForbidden());

        atualizarAcesso(funcionarioVendedor, "patricia@autosystem.com.br", "gerente", true);

        mockMvc.perform(get("/api/funcionarios").session(vendedor)).andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/eu").session(vendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value("gerente"));
    }

    @Test
    void perfilRebaixado_perdeAsRotasNaHora_masSegueLogado() throws Exception {
        MockHttpSession gerente = login("gerente@autosystem.com.br", SENHA);
        mockMvc.perform(get("/api/funcionarios").session(gerente)).andExpect(status().isOk());

        atualizarAcesso(funcionarioGerente, "gerente@autosystem.com.br", "vendedor", true);

        mockMvc.perform(get("/api/funcionarios").session(gerente)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/veiculos").session(gerente)).andExpect(status().isOk());
    }

    @Test
    void emailAlterado_sessaoContinua_eEuDevolveONovo() throws Exception {
        MockHttpSession vendedor = login("patricia@autosystem.com.br", SENHA);

        atualizarAcesso(funcionarioVendedor, "patricia.gomes@autosystem.com.br", "vendedor", true);

        mockMvc.perform(get("/api/auth/eu").session(vendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("patricia.gomes@autosystem.com.br"));
    }

    @Test
    void senhaRedefinida_derrubaASessaoAberta() throws Exception {
        MockHttpSession vendedor = login("patricia@autosystem.com.br", SENHA);

        mockMvc.perform(put("/api/funcionarios/{id}/acesso/senha", funcionarioVendedor)
                        .session(login("admin@autosystem.com.br", SENHA)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nova_senha":"senha-nova-1"}"""))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/vendas").session(vendedor)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/vendas").session(login("patricia@autosystem.com.br", "senha-nova-1")))
                .andExpect(status().isOk());
    }

    @Test
    void trocaDaPropriaSenha_mantemEstaSessao_eDerrubaAsOutras() throws Exception {
        MockHttpSession estaSessao = login("patricia@autosystem.com.br", SENHA);
        MockHttpSession outroAparelho = login("patricia@autosystem.com.br", SENHA);

        mockMvc.perform(put("/api/auth/senha").session(estaSessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"senha_atual":"123456","nova_senha":"senha-nova-1"}"""))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/eu").session(estaSessao)).andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/eu").session(outroAparelho)).andExpect(status().isUnauthorized());
    }

    @Test
    void contaRemovidaDoBanco_perdeASessao() throws Exception {
        MockHttpSession vendedor = login("patricia@autosystem.com.br", SENHA);

        jdbc.update("DELETE FROM usuarios WHERE email = 'patricia@autosystem.com.br'");

        mockMvc.perform(get("/api/vendas").session(vendedor)).andExpect(status().isUnauthorized());
    }

    @Test
    void contaSemMudanca_segueComAMesmaSessao() throws Exception {
        MockHttpSession vendedor = login("patricia@autosystem.com.br", SENHA);
        String id = vendedor.getId();

        mockMvc.perform(get("/api/vendas").session(vendedor)).andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/eu").session(vendedor)).andExpect(status().isOk());

        assertThat(vendedor.isInvalid()).isFalse();
        assertThat(vendedor.getId()).isEqualTo(id);
    }

    // ---- apoio ----

    // Sempre pelo administrador, que abre uma sessao propria para a mudanca.
    private void atualizarAcesso(long funcionarioId, String email, String perfil, boolean ativo) throws Exception {
        mockMvc.perform(put("/api/funcionarios/{id}/acesso", funcionarioId)
                        .session(login("admin@autosystem.com.br", SENHA)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","perfil":"%s","ativo":%s}""".formatted(email, perfil, ativo)))
                .andExpect(status().isOk());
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
