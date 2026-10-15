package br.com.autosystem.commons.security;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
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
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato: 401/403 barrados pelos filtros de seguranca saem no mesmo ProblemDetail { erro } dos
// erros do GlobalExceptionHandler; CSRF ausente ou errado nao e "sem permissao", e pede recarregar.
@AutoConfigureMockMvc
class ErrosDeAcessoContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";
    private static final String CSRF_INVALIDO =
            "Não foi possível validar a sua sessão. Recarregue a página e tente novamente.";
    private static final String VEICULO = """
            {"marca":"Honda","modelo":"Civic","ano":2022,"cor":"Prata","quilometragem":1000,
             "preco":100000.00,"placa":"CSR1F23","status":"disponivel"}""";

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
        salvarUsuario("admin@autosystem.com.br", Perfil.ADMIN, null);
        salvarUsuario("patricia@autosystem.com.br", Perfil.VENDEDOR, salvarVendedor());
    }

    @Test
    void semSessao_401NoFormatoProblemDetail() throws Exception {
        mockMvc.perform(get("/api/vendas"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Não autorizado"))
                .andExpect(jsonPath("$.instance").value("/api/vendas"))
                .andExpect(jsonPath("$.erro").value("Autenticação necessária."));
    }

    @Test
    void vendedorEmRotaDeGerencia_403NoFormatoProblemDetail() throws Exception {
        mockMvc.perform(get("/api/funcionarios").session(login("patricia@autosystem.com.br")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acesso negado"))
                .andExpect(jsonPath("$.erro").value("Você não tem permissão para acessar este recurso."));
    }

    @Test
    void escritaSemTokenCsrf_403PedeParaRecarregar() throws Exception {
        mockMvc.perform(post("/api/veiculos").session(login("admin@autosystem.com.br"))
                        .contentType(MediaType.APPLICATION_JSON).content(VEICULO))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.erro").value(CSRF_INVALIDO));
    }

    @Test
    void escritaComTokenCsrfQueNaoConfere_403PedeParaRecarregar() throws Exception {
        mockMvc.perform(post("/api/veiculos").session(login("admin@autosystem.com.br"))
                        .cookie(new Cookie("XSRF-TOKEN", "token-do-cookie"))
                        .header("X-XSRF-TOKEN", "outro-token")
                        .contentType(MediaType.APPLICATION_JSON).content(VEICULO))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(CSRF_INVALIDO));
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

    private long salvarVendedor() {
        Funcionario funcionario = new Funcionario();
        funcionario.setNome("Patrícia Gomes");
        funcionario.setCpf("22222222222");
        funcionario.setTelefone("(34) 99999-1001");
        funcionario.setCargo(Cargo.VENDEDOR);
        funcionario.setComissao(BigDecimal.ZERO);
        funcionario.setStatus(StatusFuncionario.ATIVO);
        funcionario.setDataAdmissao(LocalDate.of(2025, 2, 10));
        return funcionarioRepository.save(funcionario).getId();
    }
}
