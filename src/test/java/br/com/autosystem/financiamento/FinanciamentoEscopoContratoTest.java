package br.com.autosystem.financiamento;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Financiamentos por perfil, com o filtro de segurança LIGADO e login de verdade: vendedor só vê e
// registra os próprios contratos; registrar parcela é de admin/gerente.
@AutoConfigureMockMvc
class FinanciamentoEscopoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    private Long cliente;
    private Long contratoDaBeatriz;

    @BeforeEach
    void seed() {
        Long alan = vendedorAtivo("Alan Ferreira");
        Long beatriz = vendedorAtivo("Beatriz Ramos");
        conta("alan@autosystem.com.br", Perfil.VENDEDOR, alan);
        conta("gerente@autosystem.com.br", Perfil.GERENTE, null);

        cliente = jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Cliente X', '52998224725', '34999990000') RETURNING id",
                Long.class);
        contrato(veiculo("AAA0001"), alan);
        contratoDaBeatriz = contrato(veiculo("BBB0002"), beatriz);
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

    private Long veiculo(String placa) {
        return jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, ?, 'disponivel') RETURNING id""",
                Long.class, placa);
    }

    private Long contrato(Long veiculoId, Long vendedorId) {
        return jdbc.queryForObject("""
                INSERT INTO financiamentos (cliente_id, veiculo_id, vendedor_id, banco_id, valor_veiculo, entrada,
                    valor_financiado, parcelas, taxa_mensal, valor_parcela, valor_total_financiamento, inicio,
                    status)
                VALUES (?, ?, ?, ?, 100000.00, 20000.00, 80000.00, 48, 0.0189, 2400.00, 115200.00,
                    DATE '2026-10-05', 'aguardando_primeira_parcela') RETURNING id""",
                Long.class, cliente, veiculoId, vendedorId, bancoParceiro());
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    @Test
    void vendedor_listaSoOsPropriosContratos() throws Exception {
        mockMvc.perform(get("/api/financiamentos").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vendedor").value("Alan Ferreira"));
    }

    @Test
    void gerente_listaTodosOsContratos() throws Exception {
        mockMvc.perform(get("/api/financiamentos").session(login("gerente@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void vendedor_registraSempreEmNomeProprio_mesmoInformandoOutroVendedor() throws Exception {
        String corpo = """
                {"cliente_id":%d,"veiculo_id":%d,"vendedor":"Beatriz Ramos","banco_id":%d,"valor_veiculo":100000.00,
                 "entrada":20000.00,"valor_financiado":80000.00,"parcelas":48,"taxa_mensal":0.0189,"inicio":"%s"}
                """.formatted(cliente, veiculo("CCC0003"), bancoParceiro(), java.time.LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO).plusDays(10));

        mockMvc.perform(post("/api/financiamentos").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"));
    }

    @Test
    void vendedor_naoConfirmaAPrimeiraParcela_403() throws Exception {
        mockMvc.perform(post("/api/financiamentos/{id}/primeira-parcela", contratoDaBeatriz)
                        .session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(dataDePagamentoDeHoje()))
                .andExpect(status().isForbidden());
    }

    @Test
    void gerente_confirmaAPrimeiraParcela_200() throws Exception {
        mockMvc.perform(post("/api/financiamentos/{id}/primeira-parcela", contratoDaBeatriz)
                        .session(login("gerente@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(dataDePagamentoDeHoje()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("primeira_parcela_paga"));
    }

    private static String dataDePagamentoDeHoje() {
        return "{\"data_pagamento\":\"" + java.time.LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO) + "\"}";
    }

    @Test
    void vendedor_podeSimular() throws Exception {
        mockMvc.perform(post("/api/financiamentos/simular").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor_veiculo":100000.00,"entrada":20000.00,"parcelas":48,"taxa_mensal":0.0189}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financiado").value(80000.00));
    }

    // ---- vendedor pelo vendedor_id e vendedor logado que nao e vendedor ativo ----

    private String corpoContrato(Long veiculoId, String vendedorJson) {
        return """
                {"cliente_id":%d,"veiculo_id":%d,%s"banco_id":%d,"valor_veiculo":100000.00,
                 "entrada":20000.00,"valor_financiado":80000.00,"parcelas":48,"taxa_mensal":0.0189,"inicio":"%s"}
                """.formatted(cliente, veiculoId, vendedorJson, bancoParceiro(),
                java.time.LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO).plusDays(10));
    }

    @Test
    void gerente_comVendedorIdDeHomonimo_contratoNoVendedorCerto() throws Exception {
        Long outroAlan = vendedorAtivo("Alan Ferreira");

        mockMvc.perform(post("/api/financiamentos").session(login("gerente@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoContrato(veiculo("DDD0004"), "\"vendedor_id\":" + outroAlan + ",")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor_id").value(outroAlan.intValue()))
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"));

        assertThat(jdbc.queryForObject("SELECT vendedor_id FROM financiamentos ORDER BY id DESC LIMIT 1", Long.class))
                .isEqualTo(outroAlan);
    }

    @Test
    void gerente_soPeloNomeDeHomonimos_422() throws Exception {
        vendedorAtivo("Alan Ferreira");

        mockMvc.perform(post("/api/financiamentos").session(login("gerente@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoContrato(veiculo("EEE0005"), "\"vendedor\":\"Alan Ferreira\",")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value(
                        "Há mais de um vendedor ativo com este nome. Escolha o vendedor na lista (vendedor_id)."));
    }

    // Um mecanico com conta de perfil vendedor nao registra financiamento em nome proprio.
    @Test
    void contaVendedorDeFuncionarioQueNaoEVendedor_403() throws Exception {
        Long mecanico = jdbc.queryForObject("""
                INSERT INTO funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES ('Mecanico Teste', '24681357928', '34999990000', 'mecanico', 0, 'ativo', DATE '2025-01-01')
                RETURNING id""", Long.class);
        conta("mecanico@autosystem.com.br", Perfil.VENDEDOR, mecanico);

        mockMvc.perform(post("/api/financiamentos").session(login("mecanico@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoContrato(veiculo("FFF0006"), "")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").value(
                        "Sua conta não é de um vendedor ativo, então não é possível registrar financiamentos em seu nome."));
    }
}
