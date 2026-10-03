package br.com.autosystem;

import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

// Card E1 de ponta a ponta: Tomcat de verdade numa porta aleatoria e HTTP real (sem MockMvc). O mesmo
// servidor entrega o front (static/) e a API, como no java -jar. O front aqui e uma pagina de teste
// (src/test/resources/static), para o teste valer tambem com -Pskip-frontend, quando o build do
// front nao roda. min-response-size=1: a pagina de teste e menor que os 2 KB a partir dos quais o
// Tomcat comprime.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.compression.min-response-size=1")
class FrontNoMonolitoHttpTest extends IntegracaoTest {

    private static final String EMAIL = "admin@autosystem.com.br";
    private static final String SENHA = "123456";

    @LocalServerPort
    int porta;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    private CookieManager cookies;
    private HttpClient http;

    // Um "navegador" por teste: guarda os cookies e os reenvia para a mesma origem.
    @BeforeEach
    void navegador() {
        cookies = new CookieManager();
        http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).cookieHandler(cookies).build();
    }

    private HttpRequest.Builder requisicao(String caminho) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho));
    }

    private HttpResponse<String> get(String caminho) throws Exception {
        return http.send(requisicao(caminho).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String caminho, String json, String... headers) throws Exception {
        HttpRequest.Builder req = requisicao(caminho)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (headers.length > 0) {
            req.headers(headers);
        }
        return http.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String cookie(String nome) {
        return cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals(nome))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElse(null);
    }

    @Test
    void raiz_entregaOIndexDoFront_semLogin_eSemCache() throws Exception {
        HttpResponse<String> resposta = get("/");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Content-Type").orElseThrow()).startsWith("text/html");
        assertThat(resposta.body()).contains("AutoSystem (front de teste)");
        // Sem cache no index: versao nova do front aparece no proximo carregamento.
        assertThat(resposta.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
    }

    // Os arquivos de /assets tem hash no nome: cache de um ano, e saem comprimidos.
    @Test
    void arquivoDeAssets_temCacheDeUmAno_eSaiComprimido() throws Exception {
        HttpResponse<byte[]> resposta = http.send(
                requisicao("/assets/app-teste.js").header("Accept-Encoding", "gzip").GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Content-Type").orElseThrow()).contains("javascript");
        assertThat(resposta.headers().firstValue("Cache-Control").orElseThrow())
                .isEqualTo("max-age=31536000, public, immutable");
        assertThat(resposta.headers().firstValue("Content-Encoding")).contains("gzip");
    }

    // A navegacao do front e por hash (#/estoque): o servidor nunca recebe a rota da tela, entao nao
    // ha fallback para o index. Caminho que nao e arquivo nem API e 404.
    @Test
    void caminhoDeTela_naoTemFallbackParaOIndex_404() throws Exception {
        HttpResponse<String> resposta = get("/estoque");

        assertThat(resposta.statusCode()).isEqualTo(404);
        assertThat(resposta.body()).contains("Recurso não encontrado.").doesNotContain("front de teste");
    }

    @Test
    void apiNaMesmaPorta_respondeEContinuaExigindoLogin() throws Exception {
        HttpResponse<String> saude = get("/actuator/health");
        assertThat(saude.statusCode()).isEqualTo(200);
        assertThat(saude.body()).contains("\"status\":\"UP\"");

        HttpResponse<String> semSessao = get("/api/auth/eu");
        assertThat(semSessao.statusCode()).isEqualTo(401);
        assertThat(semSessao.body()).contains("Autenticação necessária.");
    }

    // Mesma origem: o back nao libera CORS. Pagina de outro site nao recebe permissao para ler a API,
    // nem na requisicao simples nem na de verificacao (preflight).
    @Test
    void outraOrigem_naoRecebePermissaoDeCors() throws Exception {
        HttpResponse<String> simples = http.send(
                requisicao("/api/auth/eu").header("Origin", "http://outro-site.example").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(simples.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();

        HttpResponse<String> preflight = http.send(
                requisicao("/api/vendas")
                        .header("Origin", "http://outro-site.example")
                        .header("Access-Control-Request-Method", "POST")
                        .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(preflight.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(preflight.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }

    // O caminho que o SPA faz (frontend/src/api/client.ts): abre a pagina, entra, e nas escritas
    // reenvia o cookie XSRF-TOKEN no header X-XSRF-TOKEN. Os testes de contrato usam o atalho
    // csrf() do MockMvc; aqui e o cookie de verdade, na mesma origem.
    @Test
    void caminhoDoSpa_paginaLoginEEscritaComOTokenDoCookie() throws Exception {
        Usuario admin = new Usuario();
        admin.setNome("Administrador");
        admin.setEmail(EMAIL);
        admin.setSenha(passwordEncoder.encode(SENHA));
        admin.setPerfil(Perfil.ADMIN);
        admin.setAtivo(true);
        usuarioRepository.save(admin);

        assertThat(get("/").statusCode()).isEqualTo(200);
        assertThat(cookie("XSRF-TOKEN")).isNotBlank(); // ja vem com a pagina, antes do login

        HttpResponse<String> login = post("/api/auth/login",
                "{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(EMAIL, SENHA));
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(cookie("JSESSIONID")).isNotBlank();

        HttpResponse<String> eu = get("/api/auth/eu");
        assertThat(eu.statusCode()).isEqualTo(200);
        assertThat(eu.body()).contains(EMAIL);

        // Escrita sem o header: recusada, mesmo com a sessao valida.
        assertThat(post("/api/auth/logout", "").statusCode()).isEqualTo(403);
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(200);

        assertThat(post("/api/auth/logout", "", "X-XSRF-TOKEN", cookie("XSRF-TOKEN")).statusCode()).isEqualTo(204);
        assertThat(get("/api/auth/eu").statusCode()).isEqualTo(401);
    }
}
