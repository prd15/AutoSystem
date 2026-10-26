package br.com.autosystem;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// A aplicacao subindo com o perfil demo de verdade (application-demo.yml), num Postgres vazio do
// Testcontainers: e o que o compose.demo.yaml faz. Nao estende IntegracaoTest de proposito: o TRUNCATE
// de cada teste apagaria o seed carregado na subida.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"test", "demo"})
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
class PerfilDemoIntegrationTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    private MvcResult login(String email, String senha) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, senha)))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Test
    void sobeComOSeedDeExemplo() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM veiculos", Integer.class)).isEqualTo(15);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM clientes", Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM funcionarios", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vendas", Integer.class)).isPositive();
    }

    @Test
    void contasDeExemplo_entramComSenha123456_eAListaDeVeiculosTem15() throws Exception {
        MockHttpSession admin = (MockHttpSession) login("admin@autosystem.com.br", "123456")
                .getRequest().getSession();
        login("gerente@autosystem.com.br", "123456");
        login("patricia@autosystem.com.br", "123456");

        mockMvc.perform(get("/api/veiculos").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(15));
    }

    // Em http://localhost o navegador descartaria um cookie Secure: o login nao poderia funcionar.
    @Test
    void cookiesDeSessaoECsrf_naoSaemSecure_emHttp() throws Exception {
        MvcResult resultado = login("admin@autosystem.com.br", "123456");

        Cookie[] cookies = resultado.getResponse().getCookies();
        assertThat(cookies).isNotEmpty();
        assertThat(cookies).allSatisfy(c -> assertThat(c.getSecure()).as(c.getName()).isFalse());
    }

    @Test
    void health_anonimoVeUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
