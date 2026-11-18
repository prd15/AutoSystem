package br.com.autosystem.auth;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.assertj.core.api.SoftAssertions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Matriz de acesso completa: cada rota da API contra os quatro perfis (sem login, vendedor, gerente
// e admin), com o filtro de seguranca ligado e sessao de verdade (login em /api/auth/login, que
// tambem passa pela revalidacao da sessao no banco). Para cada rota:
//  - sem login: 401 com { erro };
//  - perfil sem permissao: 403 com { erro };
//  - perfil com permissao: passa pela seguranca (nem 401 nem 403) e nao responde 5xx nem com corpo
//    vazio e id inexistente, porque o erro de negocio e sempre 4xx.
// A tabela abaixo e a especificacao da matriz; o teste de completude obriga toda rota nova a
// declarar aqui quem pode acessa-la.
@AutoConfigureMockMvc
class AcessoPorRotaContratoTest extends IntegracaoTest {

    private static final String SENHA = "123456";
    private static final String ID_INEXISTENTE = "999999";

    private static final Set<Perfil> TODOS = EnumSet.allOf(Perfil.class);
    private static final Set<Perfil> GESTAO = EnumSet.of(Perfil.ADMIN, Perfil.GERENTE);
    private static final Set<Perfil> SO_ADMIN = EnumSet.of(Perfil.ADMIN);

    // Rotas publicas: ficam fora da matriz (o comportamento delas esta em AuthContratoTest).
    private static final Set<String> PUBLICAS = Set.of("POST /api/auth/login", "POST /api/auth/logout");

    record Rota(HttpMethod metodo, String caminho, Set<Perfil> permitidos) {
        @Override
        public String toString() {
            return metodo + " " + caminho;
        }
    }

    static Stream<Rota> rotas() {
        return Stream.of(
                new Rota(GET, "/api/auth/eu", TODOS),
                new Rota(PUT, "/api/auth/conta", TODOS),
                new Rota(PUT, "/api/auth/senha", TODOS),

                new Rota(GET, "/api/clientes", TODOS),
                new Rota(GET, "/api/clientes/{id}", TODOS),
                new Rota(POST, "/api/clientes", TODOS),
                new Rota(PUT, "/api/clientes/{id}", TODOS),

                new Rota(GET, "/api/configuracoes", TODOS),
                new Rota(PUT, "/api/configuracoes", SO_ADMIN),

                new Rota(GET, "/api/consorcios/grupos", TODOS),
                new Rota(PUT, "/api/consorcios/grupos/{codigo}/administradora", SO_ADMIN),
                new Rota(GET, "/api/consorcios", TODOS),
                new Rota(POST, "/api/consorcios", TODOS),
                new Rota(PUT, "/api/consorcios/{id}", TODOS),
                new Rota(POST, "/api/consorcios/{id}/primeira-parcela", GESTAO),
                new Rota(DELETE, "/api/consorcios/{id}", GESTAO),

                new Rota(GET, "/api/comissoes", GESTAO),
                new Rota(POST, "/api/comissoes/pagar", GESTAO),

                new Rota(GET, "/api/financeiro/resumo", GESTAO),
                new Rota(GET, "/api/financeiro/fluxo-mensal", GESTAO),
                new Rota(GET, "/api/financeiro/saidas-por-categoria", GESTAO),

                new Rota(GET, "/api/lancamentos", GESTAO),
                new Rota(POST, "/api/lancamentos", GESTAO),
                new Rota(PUT, "/api/lancamentos/{id}", GESTAO),
                new Rota(PATCH, "/api/lancamentos/{id}/quitar", GESTAO),
                new Rota(DELETE, "/api/lancamentos/{id}", GESTAO),

                new Rota(GET, "/api/financiamentos", TODOS),
                new Rota(POST, "/api/financiamentos", TODOS),
                new Rota(POST, "/api/financiamentos/simular", TODOS),
                new Rota(POST, "/api/financiamentos/{id}/primeira-parcela", GESTAO),
                new Rota(PATCH, "/api/financiamentos/{id}/status", GESTAO),

                new Rota(GET, "/api/funcionarios", GESTAO),
                new Rota(GET, "/api/funcionarios/vendedores-ativos", TODOS),
                new Rota(POST, "/api/funcionarios", GESTAO),
                new Rota(PUT, "/api/funcionarios/{id}", GESTAO),
                new Rota(POST, "/api/funcionarios/{id}/acesso", GESTAO),
                new Rota(PUT, "/api/funcionarios/{id}/acesso", GESTAO),
                new Rota(PUT, "/api/funcionarios/{id}/acesso/senha", GESTAO),

                new Rota(GET, "/api/parceiros", TODOS),
                new Rota(GET, "/api/parceiros/{id}", TODOS),
                new Rota(POST, "/api/parceiros", SO_ADMIN),
                new Rota(PUT, "/api/parceiros/{id}", SO_ADMIN),

                new Rota(GET, "/api/indicadores", TODOS),
                new Rota(GET, "/api/indicadores/faturamento-mensal", TODOS),
                new Rota(GET, "/api/indicadores/estoque-por-marca", TODOS),

                new Rota(GET, "/api/relatorios", GESTAO),

                new Rota(GET, "/api/reservas", TODOS),
                new Rota(POST, "/api/reservas", TODOS),
                new Rota(POST, "/api/reservas/{id}/cancelar", TODOS),
                new Rota(GET, "/api/veiculos/{id}/reserva", TODOS),

                new Rota(GET, "/api/usuarios", SO_ADMIN),
                new Rota(GET, "/api/usuarios/{id}", SO_ADMIN),

                new Rota(GET, "/api/veiculos", TODOS),
                new Rota(GET, "/api/veiculos/marcas", TODOS),
                new Rota(GET, "/api/veiculos/vendaveis", TODOS),
                new Rota(GET, "/api/veiculos/{id}", TODOS),
                new Rota(POST, "/api/veiculos", GESTAO),
                new Rota(PUT, "/api/veiculos/{id}", GESTAO),
                new Rota(DELETE, "/api/veiculos/{id}", GESTAO),

                new Rota(GET, "/api/vendas", TODOS),
                new Rota(GET, "/api/vendas/{id}", TODOS),
                new Rota(POST, "/api/vendas", TODOS),
                new Rota(POST, "/api/vendas/com-financiamento", TODOS));
    }

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping handlerMapping;

    private final Map<Perfil, MockHttpSession> sessoes = new EnumMap<>(Perfil.class);

    @BeforeEach
    void entrarComOsTresPerfis() throws Exception {
        String hash = passwordEncoder.encode(SENHA);
        salvarUsuario("admin@autosystem.com.br", Perfil.ADMIN, null, hash);
        salvarUsuario("gerente@autosystem.com.br", Perfil.GERENTE, funcionario("Gerente da Loja", "gerente"), hash);
        salvarUsuario("vendedor@autosystem.com.br", Perfil.VENDEDOR, funcionario("Patrícia Gomes", "vendedor"), hash);

        sessoes.put(Perfil.ADMIN, login("admin@autosystem.com.br"));
        sessoes.put(Perfil.GERENTE, login("gerente@autosystem.com.br"));
        sessoes.put(Perfil.VENDEDOR, login("vendedor@autosystem.com.br"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rotas")
    void cadaRota_respeitaAMatrizDeAcesso(Rota rota) throws Exception {
        MockHttpServletResponse semLogin = mockMvc.perform(requisicao(rota)).andReturn().getResponse();
        Map<Perfil, MockHttpServletResponse> porPerfil = new EnumMap<>(Perfil.class);
        for (Perfil perfil : Perfil.values()) {
            porPerfil.put(perfil, mockMvc.perform(requisicao(rota).session(sessoes.get(perfil))).andReturn().getResponse());
        }

        SoftAssertions.assertSoftly(s -> {
            s.assertThat(semLogin.getStatus()).as("%s sem login", rota).isEqualTo(401);
            s.assertThat(conteudo(semLogin)).as("%s sem login: corpo { erro }", rota).contains("\"erro\"");

            porPerfil.forEach((perfil, resp) -> {
                if (rota.permitidos().contains(perfil)) {
                    s.assertThat(resp.getStatus()).as("%s como %s (permitido)", rota, perfil)
                            .isNotIn(401, 403).isLessThan(500);
                } else {
                    s.assertThat(resp.getStatus()).as("%s como %s (negado)", rota, perfil).isEqualTo(403);
                    s.assertThat(conteudo(resp)).as("%s como %s: corpo { erro }", rota, perfil).contains("\"erro\"");
                }
            });
        });
    }

    // Toda rota mapeada em /api precisa estar na matriz (ou entre as publicas): quem criar um
    // endpoint novo e obrigado a dizer aqui quais perfis podem usa-lo.
    @Test
    void todaRotaDaApi_estaDeclaradaNaMatriz() {
        Set<String> declaradas = rotas().map(Rota::toString).collect(Collectors.toCollection(HashSet::new));
        declaradas.addAll(PUBLICAS);

        Set<String> mapeadas = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPatternValues().stream()
                        .filter(caminho -> caminho.startsWith("/api/"))
                        .flatMap(caminho -> info.getMethodsCondition().getMethods().stream()
                                .map(metodo -> metodo.name() + " " + caminho)))
                .collect(Collectors.toSet());

        assertThat(declaradas).containsExactlyInAnyOrderElementsOf(mapeadas);
    }

    // Corpo vazio e id inexistente: o suficiente para atravessar a seguranca sem depender de dado.
    private MockHttpServletRequestBuilder requisicao(Rota rota) {
        MockHttpServletRequestBuilder req = request(rota.metodo(), rota.caminho(), ID_INEXISTENTE);
        if (rota.metodo() != GET) {
            req.with(csrf());
        }
        if (rota.metodo() == POST || rota.metodo() == PUT || rota.metodo() == PATCH) {
            req.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        return req;
    }

    private static String conteudo(MockHttpServletResponse resp) {
        try {
            return resp.getContentAsString();
        } catch (Exception e) {
            return "";
        }
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(request(POST, "/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"%s"}""".formatted(email, SENHA)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    private Long funcionario(String nome, String cargo) {
        return jdbc.queryForObject("""
                INSERT INTO funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES (?, ?, '(34) 99999-1001', ?, 0, 'ativo', DATE '2025-01-01')
                RETURNING id""", Long.class, nome, cargo.equals("gerente") ? "11144477735" : "52998224725", cargo);
    }

    private void salvarUsuario(String email, Perfil perfil, Long funcionarioId, String hash) {
        Usuario usuario = new Usuario();
        usuario.setNome(email);
        usuario.setEmail(email);
        usuario.setSenha(hash);
        usuario.setPerfil(perfil);
        usuario.setAtivo(true);
        usuario.setFuncionarioId(funcionarioId);
        usuarioRepository.save(usuario);
    }
}
