package br.com.autosystem;

import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Card E2: a aplicacao subindo com o perfil prod de verdade (application-prod.yml), num Postgres
// vazio do Testcontainers. As variaveis do banco so precisam existir para o perfil subir (a conexao
// vem do container); as do administrador inicial sao as que o AdminInicial usa na subida.
// Nao estende IntegracaoTest de proposito: o TRUNCATE de cada teste apagaria o admin criado na subida.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "DB_HOST=testcontainers", "DB_NAME=testcontainers", "DB_USER=testcontainers", "DB_PASS=testcontainers",
        "ADMIN_EMAIL=Dono@Loja.com.br", "ADMIN_SENHA=senha-do-teste"})
@ActiveProfiles({"test", "prod"})
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class PerfilProdIntegrationTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    Flyway flyway;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;
    @LocalServerPort
    int porta;

    private MockHttpSession login(String email, String senha) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, senha)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    private MockHttpSession admin() throws Exception {
        return login("dono@loja.com.br", "senha-do-teste");
    }

    // Banco vazio na primeira subida: o administrador nasce das variaveis e ja consegue entrar.
    @Test
    void adminInicial_nasceDasVariaveisNaSubida_comSenhaEmHash_eEntraPelaApi() throws Exception {
        String hash = jdbc.queryForObject(
                "SELECT senha FROM usuarios WHERE email = 'dono@loja.com.br' AND perfil = 'ADMIN' AND ativo", String.class);
        assertThat(hash).startsWith("$2").doesNotContain("senha-do-teste");

        mockMvc.perform(get("/api/auth/eu").session(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value("admin"))
                .andExpect(jsonPath("$.email").value("dono@loja.com.br"));
    }

    // So as migrations: nada do seed de exemplo do desenvolvimento.
    @Test
    void bancoDeProducao_naoRecebeOSeedDeExemplo() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM veiculos", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM clientes", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM funcionarios", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE email LIKE '%@autosystem.com.br'",
                Integer.class)).isZero();
    }

    @Test
    void flyway_recusaApagarOBanco() {
        assertThatThrownBy(flyway::clean).isInstanceOf(FlywayException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios", Integer.class)).isPositive();
    }

    @Test
    void health_anonimoVeSoOStatus() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void health_detalheSoParaAdministrador() throws Exception {
        Usuario gerente = new Usuario();
        gerente.setNome("Gerente");
        gerente.setEmail("gerente@loja.com.br");
        gerente.setSenha(passwordEncoder.encode("senha-do-gerente"));
        gerente.setPerfil(Perfil.GERENTE);
        gerente.setAtivo(true);
        usuarioRepository.save(gerente);

        mockMvc.perform(get("/actuator/health").session(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.db.status").value("UP"));
        mockMvc.perform(get("/actuator/health").session(login("gerente@loja.com.br", "senha-do-gerente")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void actuator_soExpoeOHealth_mesmoParaAdministrador() throws Exception {
        MockHttpSession admin = admin();
        mockMvc.perform(get("/actuator/info").session(admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/env").session(admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
    }

    @Test
    void swagger_desligado_mesmoParaAdministrador() throws Exception {
        MockHttpSession admin = admin();
        mockMvc.perform(get("/v3/api-docs").session(admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui.html").session(admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui/index.html").session(admin)).andExpect(status().isNotFound());
    }

    // Erro de cliente antes mesmo do Spring: requisicao que o Tomcat nao consegue ler (scanner de
    // porta, HTTPS batendo na porta HTTP). Volta 400 e nao deixa stack trace no log.
    @Test
    void requisicaoMalformada_volta400_semStackTraceNoLog(CapturedOutput log) throws Exception {
        try (Socket conexao = new Socket("localhost", porta)) {
            conexao.setSoTimeout(5000);
            conexao.getOutputStream().write("GET /a b c HTTP/1.1\r\nHost: localhost\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
            conexao.getOutputStream().flush();
            String resposta = new String(conexao.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
            assertThat(resposta).startsWith("HTTP/1.1 400");
        }

        assertThat(log.getAll()).doesNotContain("Error parsing HTTP request").doesNotContain("\tat ");
    }

    // HTTPS na frente da aplicacao: o proxy (Caddyfile) repassa X-Forwarded-Proto e X-Forwarded-Host.
    // Os dois cookies saem Secure, o de sessao tambem HttpOnly e SameSite=Lax, e o HSTS vale para o
    // dominio publico.
    @Test
    void login_atrasDoProxyHttps_cookiesSecure_eHstsNoDominio() throws Exception {
        HttpResponse<String> resposta = loginPelaPorta("loja.exemplo.com.br");

        assertThat(resposta.statusCode()).isEqualTo(200);
        List<String> cookies = resposta.headers().allValues("set-cookie");
        assertThat(cookies).anySatisfy(c -> assertThat(c).startsWith("JSESSIONID=")
                .contains("; Secure").contains("; HttpOnly").containsIgnoringCase("SameSite=Lax"));
        assertThat(cookies).anySatisfy(c -> assertThat(c).startsWith("XSRF-TOKEN=").contains("; Secure"));
        assertThat(resposta.headers().firstValue("strict-transport-security"))
                .hasValueSatisfying(hsts -> assertThat(hsts).contains("max-age=31536000"));
    }

    // Testando o compose de producao na propria maquina (https://localhost): sem HSTS, para o navegador
    // nao passar a forcar HTTPS no servidor de desenvolvimento, que tambem roda em localhost.
    @Test
    void hsts_naoValeParaLocalhost() throws Exception {
        HttpResponse<String> resposta = loginPelaPorta("localhost");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("strict-transport-security")).isEmpty();
    }

    // O perfil prod liga o Secure por conta propria: se o proxy deixar de mandar X-Forwarded-Proto, os
    // cookies de sessao e do CSRF continuam sem poder viajar por HTTP.
    @Test
    void cookies_continuamSecure_semOsCabecalhosDoProxy() throws Exception {
        HttpResponse<String> resposta = loginPelaPorta(null);

        assertThat(resposta.statusCode()).isEqualTo(200);
        List<String> cookies = resposta.headers().allValues("set-cookie");
        assertThat(cookies).anySatisfy(c -> assertThat(c).startsWith("JSESSIONID=").contains("; Secure"));
        assertThat(cookies).anySatisfy(c -> assertThat(c).startsWith("XSRF-TOKEN=").contains("; Secure"));
    }

    // Login direto na porta da aplicacao, como o proxy faz. Com 'host', simula a requisicao que chegou
    // ao proxy por HTTPS nesse endereco; sem ele, uma requisicao HTTP sem proxy nenhum.
    private HttpResponse<String> loginPelaPorta(String host) throws Exception {
        HttpRequest.Builder requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email":"dono@loja.com.br","senha":"senha-do-teste"}"""));
        if (host != null) {
            requisicao.header("X-Forwarded-Proto", "https")
                    .header("X-Forwarded-Host", host)
                    .header("X-Forwarded-For", "203.0.113.10");
        }
        try (HttpClient cliente = HttpClient.newHttpClient()) {
            return cliente.send(requisicao.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
