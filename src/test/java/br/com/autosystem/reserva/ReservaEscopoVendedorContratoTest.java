package br.com.autosystem.reserva;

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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Decisao do P.O. de 05/11/2026: vendedor reserva e cancela so as proprias reservas (em nome proprio,
// mesmo pedindo outro vendedor no corpo); gerente e admin, todas. Filtro de seguranca LIGADO e login real.
@AutoConfigureMockMvc
class ReservaEscopoVendedorContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    private Long alan;
    private Long beatriz;
    private Long cliente;

    @BeforeEach
    void seed() {
        alan = vendedorAtivo("Alan Ferreira");
        beatriz = vendedorAtivo("Beatriz Ramos");
        conta("alan@autosystem.com.br", Perfil.VENDEDOR, alan);
        conta("gerente@autosystem.com.br", Perfil.GERENTE, null);
        conta("semvinculo@autosystem.com.br", Perfil.VENDEDOR, null);
        cliente = jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone) VALUES ('Marina Alves Ribeiro', '52998224725', '34999990000')
                RETURNING id""", Long.class);
    }

    @Test
    void vendedor_reservandoEmNomeDeOutro_reservaSaiNoNomeDele() throws Exception {
        mockMvc.perform(post("/api/reservas").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculo("ALN1A11"), beatriz)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor_id").value(alan))
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"));
    }

    @Test
    void gerente_reservaEmNomeDoVendedorEscolhido() throws Exception {
        mockMvc.perform(post("/api/reservas").session(login("gerente@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculo("GER1A11"), beatriz)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"));
    }

    @Test
    void vendedor_cancelandoReservaDeOutro_retorna403_eGerenteCancela() throws Exception {
        Long daBeatriz = reservaDe(beatriz, veiculo("BEA1A11"));

        mockMvc.perform(post("/api/reservas/{id}/cancelar", daBeatriz).session(login("alan@autosystem.com.br")).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value("Você não tem permissão para acessar uma reserva de outro vendedor."));

        mockMvc.perform(post("/api/reservas/{id}/cancelar", daBeatriz).session(login("gerente@autosystem.com.br")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelada"));
    }

    @Test
    void vendedor_cancelaAPropria() throws Exception {
        Long doAlan = reservaDe(alan, veiculo("ALN2B22"));

        mockMvc.perform(post("/api/reservas/{id}/cancelar", doAlan).session(login("alan@autosystem.com.br")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelada"));
    }

    // O vendedor_id da query nao abre as reservas dos outros: o vendedor ve so as proprias.
    @Test
    void vendedor_listaSoAsProprias_mesmoFiltrandoPorOutroVendedor() throws Exception {
        Long doAlan = reservaDe(alan, veiculo("ALN3C33"));
        reservaDe(beatriz, veiculo("BEA2B22"));

        mockMvc.perform(get("/api/reservas").param("vendedor_id", beatriz.toString())
                        .session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(doAlan));

        mockMvc.perform(get("/api/reservas").session(login("gerente@autosystem.com.br")))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void vendedor_lendoAReservaDoVeiculoDeOutro_retorna403() throws Exception {
        Long veiculo = veiculo("BEA3C33");
        reservaDe(beatriz, veiculo);

        mockMvc.perform(get("/api/veiculos/{id}/reserva", veiculo).session(login("alan@autosystem.com.br")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/veiculos/{id}/reserva", veiculo).session(login("gerente@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"));
    }

    @Test
    void vendedorSemVinculo_naoReserva_eNaoVeNada() throws Exception {
        reservaDe(beatriz, veiculo("BEA4D44"));
        MockHttpSession sessao = login("semvinculo@autosystem.com.br");

        mockMvc.perform(post("/api/reservas").session(sessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculo("SVN1A11"), beatriz)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(
                        "Sua conta não está vinculada a um funcionário, então não é possível registrar reservas."));
        mockMvc.perform(get("/api/reservas").session(sessao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void semLogin_retorna401() throws Exception {
        mockMvc.perform(get("/api/reservas")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/reservas").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    // ---- apoio ----

    private Long reservaDe(Long vendedorId, Long veiculoId) {
        jdbc.update("UPDATE veiculos SET status = 'reservado' WHERE id = ?", veiculoId);
        return jdbc.queryForObject("""
                INSERT INTO reservas (veiculo_id, cliente_id, vendedor_id, valor_sinal, valida_ate, status)
                VALUES (?, ?, ?, 1000.00, CURRENT_DATE + 7, 'ativa') RETURNING id""",
                Long.class, veiculoId, cliente, vendedorId);
    }

    private Long veiculo(String placa) {
        return jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, ?, 'disponivel') RETURNING id""",
                Long.class, placa);
    }

    private String corpo(Long veiculoId, Long vendedorId) {
        return """
                {"veiculo_id":%d,"cliente_id":%d,"vendedor_id":%d,"valor_sinal":1000.00}"""
                .formatted(veiculoId, cliente, vendedorId);
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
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
}
