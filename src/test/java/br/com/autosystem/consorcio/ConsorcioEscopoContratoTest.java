package br.com.autosystem.consorcio;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Consórcios por perfil, com o filtro de segurança LIGADO e login de verdade: vendedor vê, registra e
// altera só as próprias cotas; excluir é de admin/gerente.
@AutoConfigureMockMvc
class ConsorcioEscopoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    private Long cliente;
    private Long cotaDoAlan;
    private Long cotaDaBeatriz;

    @BeforeEach
    void seed() {
        Long alan = vendedorAtivo("Alan Ferreira");
        administradoraNosGrupos();
        Long beatriz = vendedorAtivo("Beatriz Ramos");
        conta("alan@autosystem.com.br", Perfil.VENDEDOR, alan);
        conta("gerente@autosystem.com.br", Perfil.GERENTE, null);

        cliente = jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Cliente X', '52998224725', '34999990000') RETURNING id",
                Long.class);
        cotaDoAlan = cota(11111, alan);
        cotaDaBeatriz = cota(22222, beatriz);
    }

    private void conta(String email, Perfil perfil, Long funcionarioId) {
        Usuario u = new Usuario();
        u.setNome("Conta " + email);
        u.setEmail(email);
        u.setSenha(passwordEncoder.encode("123456"));
        u.setPerfil(perfil);
        u.setAtivo(true);
        u.setFuncionarioId(funcionarioId);
        usuarioRepository.save(u);
    }

    private Long cota(int numero, Long vendedorId) {
        return jdbc.queryForObject("""
                INSERT INTO consorcios (numero_cota, cliente_id, vendedor_id, administradora_id, grupo, valor_carta,
                    taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
                    data_adesao, vencimento_primeira_parcela, status, tipo_lance)
                VALUES (?, ?, ?, ?, 'GRP-2026-02', 100000.00, 17.00, 2.00, 0.00,
                    119000.00, 80, 1487.50, DATE '2026-09-05', DATE '2026-09-05', 'em_analise', 'sem_lance') RETURNING id""",
                Long.class, numero, cliente, vendedorId, administradoraNosGrupos());
    }

    private String corpo(String vendedor) {
        return """
                {"cliente_id":%d,"vendedor":"%s","grupo":"GRP-2026-02",
                 "valor_carta":100000.00,"parcelas":80,"data_adesao":"%s","tipo_lance":"sem_lance"}
                """.formatted(cliente, vendedor, java.time.LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO));
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    @Test
    void vendedor_listaSoAsPropriasCotas() throws Exception {
        mockMvc.perform(get("/api/consorcios").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vendedor").value("Alan Ferreira"));
    }

    @Test
    void gerente_listaTodasAsCotas() throws Exception {
        mockMvc.perform(get("/api/consorcios").session(login("gerente@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void vendedor_registraSempreEmNomeProprio() throws Exception {
        mockMvc.perform(post("/api/consorcios").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo("Beatriz Ramos")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"));
    }

    @Test
    void vendedor_naoAlteraCotaDeOutro_403_masAlteraAPropria() throws Exception {
        MockHttpSession alan = login("alan@autosystem.com.br");

        mockMvc.perform(put("/api/consorcios/{id}", cotaDaBeatriz).session(alan).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo("Alan Ferreira")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").exists());

        mockMvc.perform(put("/api/consorcios/{id}", cotaDoAlan).session(alan).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo("Alan Ferreira")))
                .andExpect(status().isOk());
    }

    @Test
    void vendedor_naoExclui_403_eGerenteExclui_204() throws Exception {
        mockMvc.perform(delete("/api/consorcios/{id}", cotaDoAlan).session(login("alan@autosystem.com.br")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/consorcios/{id}", cotaDoAlan).session(login("gerente@autosystem.com.br")).with(csrf()))
                .andExpect(status().isNoContent());
    }

    // ---- vendedor pelo vendedor_id e vendedor logado que nao e vendedor ativo ----

    private String corpoPorId(Long vendedorId) {
        return """
                {"cliente_id":%d,"vendedor_id":%d,"grupo":"GRP-2026-02",
                 "valor_carta":100000.00,"parcelas":80,"data_adesao":"%s","tipo_lance":"sem_lance"}
                """.formatted(cliente, vendedorId, java.time.LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO));
    }

    @Test
    void gerente_comVendedorIdDeHomonimo_cotaNoVendedorCerto() throws Exception {
        Long outroAlan = vendedorAtivo("Alan Ferreira");

        mockMvc.perform(post("/api/consorcios").session(login("gerente@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpoPorId(outroAlan)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor_id").value(outroAlan.intValue()))
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"));

        assertThat(jdbc.queryForObject("SELECT vendedor_id FROM consorcios ORDER BY id DESC LIMIT 1", Long.class))
                .isEqualTo(outroAlan);
    }

    // Na edicao, o mesmo vendedor_id da cota continua valendo mesmo que ele tenha sido desligado, e a
    // resposta devolve o id dele (e por ele que a tela sabe qual vendedor esta na cota).
    @Test
    void gerente_editaCotaComOMesmoVendedorIdJaDesligado_200() throws Exception {
        Long vendedorDaCota = jdbc.queryForObject("SELECT vendedor_id FROM consorcios WHERE id = ?", Long.class, cotaDaBeatriz);
        jdbc.update("UPDATE funcionarios SET status = 'inativo' WHERE id = ?", vendedorDaCota);

        mockMvc.perform(put("/api/consorcios/{id}", cotaDaBeatriz).session(login("gerente@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpoPorId(vendedorDaCota)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendedor_id").value(vendedorDaCota.intValue()))
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"));
    }

    @Test
    void contaVendedorDeFuncionarioQueNaoEVendedor_403() throws Exception {
        Long mecanico = jdbc.queryForObject("""
                INSERT INTO funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES ('Mecanico Teste', '24681357928', '34999990000', 'mecanico', 0, 'ativo', DATE '2025-01-01')
                RETURNING id""", Long.class);
        conta("mecanico@autosystem.com.br", Perfil.VENDEDOR, mecanico);

        mockMvc.perform(post("/api/consorcios").session(login("mecanico@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo("Alan Ferreira")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(
                        "Sua conta não é de um vendedor ativo, então não é possível registrar consórcios em seu nome."));
    }
}
