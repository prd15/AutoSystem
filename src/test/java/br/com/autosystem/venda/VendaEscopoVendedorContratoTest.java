package br.com.autosystem.venda;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Card 114 (seguranca): o escopo do vendedor tem de valer tambem na busca por ID e no registro
// da venda, nao so na listagem. Filtro de seguranca LIGADO, como no VendaFiltroVendedorContratoTest.
@AutoConfigureMockMvc
class VendaEscopoVendedorContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    VendaRepository vendaRepository;
    @Autowired
    FuncionarioRepository funcionarioRepository;
    @Autowired
    UsuarioRepository usuarioRepository;
    @Autowired
    PasswordEncoder passwordEncoder;
    // "Hoje" do mesmo Clock (America/Sao_Paulo) do servico: com LocalDate.now() do sistema, das 21h
    // a meia-noite de Brasilia o runner em UTC ja esta no dia seguinte e a venda volta 422 (data futura).
    @Autowired
    Clock clock;

    private Cliente cliente;
    private Long vendaDoAlan;
    private Long vendaDaBeatriz;

    @BeforeEach
    void seed() {
        Funcionario alan = vendedor("Alan Ferreira", "11111111111");
        Funcionario beatriz = vendedor("Beatriz Ramos", "22222222222");

        conta("alan@autosystem.com.br", Perfil.VENDEDOR, alan.getId());
        conta("admin@autosystem.com.br", Perfil.ADMIN, null);

        cliente = new Cliente();
        cliente.setNome("Cliente X");
        cliente.setCpf("52998224725");
        cliente.setTelefone("34999990000");
        clienteRepository.save(cliente);

        vendaDoAlan = venda(alan, "AAA0001").getId();
        vendaDaBeatriz = venda(beatriz, "BBB0002").getId();
    }

    @Test
    void vendedor_lendoVendaDeOutroPorId_retorna403() throws Exception {
        mockMvc.perform(get("/api/vendas/" + vendaDaBeatriz).session(login("alan@autosystem.com.br")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").exists());
    }

    @Test
    void vendedor_lendoAPropriaVendaPorId_retorna200() throws Exception {
        mockMvc.perform(get("/api/vendas/" + vendaDoAlan).session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"));
    }

    @Test
    void admin_leQualquerVendaPorId_retorna200() throws Exception {
        mockMvc.perform(get("/api/vendas/" + vendaDaBeatriz).session(login("admin@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"));
    }

    @Test
    void vendedor_registrandoEmNomeDeOutro_vendaSaiNoNomeDele() throws Exception {
        Long veiculoId = veiculoDisponivel("CCC0003").getId();

        mockMvc.perform(post("/api/vendas").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVenda(veiculoId, "Beatriz Ramos")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.vendedor").value("Alan Ferreira"));
    }

    @Test
    void admin_registrandoEmNomeDeOutro_retorna201ComOVendedorDoCorpo() throws Exception {
        Long veiculoId = veiculoDisponivel("DDD0004").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVenda(veiculoId, "Beatriz Ramos")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.vendedor").value("Beatriz Ramos"));
    }

    // Venda orfa (vendedor_id nulo) sumiria da lista do vendedor legitimo e faltaria para comissao,
    // entao nome que nao resolve para exatamente um vendedor ativo e recusado em vez de gravado.
    @Test
    void admin_registrandoComNomeInexistente_retorna422() throws Exception {
        Long veiculoId = veiculoDisponivel("EEE0006").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVenda(veiculoId, "Fulano Que Nao Existe")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("Selecione um vendedor ativo cadastrado."));
    }

    @Test
    void admin_registrandoComNomeDeHomonimo_retorna422() throws Exception {
        vendedor("Alan Ferreira", "33333333333");
        Long veiculoId = veiculoDisponivel("FFF0007").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVenda(veiculoId, "Alan Ferreira")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor")
                        .value("H\u00e1 mais de um vendedor ativo com este nome. Escolha o vendedor na lista (vendedor_id)."));
    }

    // Nao existe regra de escopo em lancamentos, nem rota GET /api/lancamentos/{id}: o que barra o
    // vendedor e o matcher da matriz do B3 (SegurancaConfig), que cobre /api/lancamentos/** inteiro.
    // Este teste verifica esse matcher na colecao, que e a rota que existe de fato.
    @Test
    void vendedor_naoAlcancaLancamentos_barradoPeloMatcherDaMatriz() throws Exception {
        mockMvc.perform(get("/api/lancamentos").session(login("alan@autosystem.com.br")))
                .andExpect(status().isForbidden());
    }

    // Homonimos sao pessoas diferentes: a autorizacao e por vendedor_id, entao um "Alan Ferreira"
    // recem-criado nao enxerga as vendas do "Alan Ferreira" original.
    @Test
    void vendedorHomonimo_naoLeVendaDoOutro_retorna403() throws Exception {
        criarSosiaComVendaPropria();

        mockMvc.perform(get("/api/vendas/" + vendaDoAlan).session(login("sosia@autosystem.com.br")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").exists());
    }

    // Caso simetrico: cada homonimo tem a sua venda e cada um le so a propria, no detalhe...
    @Test
    void homonimos_cadaUmLeSoAPropriaVenda_noDetalhe() throws Exception {
        Long vendaDoSosia = criarSosiaComVendaPropria();

        mockMvc.perform(get("/api/vendas/" + vendaDoSosia).session(login("sosia@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(vendaDoSosia));
        mockMvc.perform(get("/api/vendas/" + vendaDoAlan).session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(vendaDoAlan));

        // ... e cruzado, cada um e barrado na venda do outro.
        mockMvc.perform(get("/api/vendas/" + vendaDoAlan).session(login("sosia@autosystem.com.br")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/vendas/" + vendaDoSosia).session(login("alan@autosystem.com.br")))
                .andExpect(status().isForbidden());
    }

    // ... e na listagem: mesmo nome, uma venda cada, um item para cada um.
    @Test
    void homonimos_cadaUmListaSoAPropriaVenda() throws Exception {
        Long vendaDoSosia = criarSosiaComVendaPropria();

        mockMvc.perform(get("/api/vendas").session(login("sosia@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(vendaDoSosia));

        mockMvc.perform(get("/api/vendas").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(vendaDoAlan));
    }

    // Segundo "Alan Ferreira", com conta propria e uma venda so dele. Devolve o id da venda.
    private Long criarSosiaComVendaPropria() {
        Funcionario sosia = vendedor("Alan Ferreira", "33333333333");
        conta("sosia@autosystem.com.br", Perfil.VENDEDOR, sosia.getId());
        return venda(sosia, "SOS0005").getId();
    }

    // Renomear o funcionario nao pode fazer ele perder as proprias vendas (o vinculo e por id).
    @Test
    void vendedorRenomeado_continuaVendoAsProprias() throws Exception {
        Funcionario alan = funcionarioRepository.findAll().stream()
                .filter(f -> "Alan Ferreira".equals(f.getNome()))
                .findFirst()
                .orElseThrow();
        alan.setNome("Alan Ferreira de Souza");
        funcionarioRepository.save(alan);

        mockMvc.perform(get("/api/vendas/" + vendaDoAlan).session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk());
    }

    // Card D1: o vendedor da venda tem de ser vendedor ativo; o logado que foi desligado nao registra.
    @Test
    void vendedorLogadoDesligado_naoRegistraVenda_422() throws Exception {
        MockHttpSession sessao = login("alan@autosystem.com.br");
        jdbc.update("UPDATE funcionarios SET status = 'inativo' WHERE nome = 'Alan Ferreira'");
        Long veiculoId = veiculoDisponivel("GGG0008").getId();

        mockMvc.perform(post("/api/vendas").session(sessao).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVenda(veiculoId, "Alan Ferreira")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("Selecione um vendedor ativo cadastrado."));
    }

    // A venda com financiamento novo tambem sai no nome do vendedor logado, e o contrato junto.
    @Test
    void vendedor_registrandoComFinanciamentoEmNomeDeOutro_vendaEContratoSaemNoNomeDele() throws Exception {
        Long veiculoId = veiculoDisponivel("HHH0009").getId();

        mockMvc.perform(post("/api/vendas/com-financiamento").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"Beatriz Ramos","valor_venda":100000.00,
                                 "data_venda":"%s","financiamento":{"banco_id":%d,"valor_veiculo":100000.00,
                                 "entrada":20000.00,"parcelas":48,"taxa_mensal":0.0189,"inicio":"%s"}}"""
                                .formatted(veiculoId, cliente.getId(), LocalDate.now(clock), bancoParceiro(),
                                        LocalDate.now(clock).plusDays(10))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$.venda.financiamento.vendedor").value("Alan Ferreira"));
    }

    // Os indicadores do envelope tem o escopo do GET /api/indicadores: o vendedor ve so os numeros dele.
    @Test
    void vendedor_indicadoresDoEnvelope_contamSoAsVendasDele() throws Exception {
        Long veiculoId = veiculoDisponivel("JJJ0010").getId();

        mockMvc.perform(post("/api/vendas").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVenda(veiculoId, "Alan Ferreira")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.indicadores.vendas_no_mes").value(1));
    }

    private String corpoVenda(Long veiculoId, String vendedor) {
        return """
                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"%s","valor_venda":100000.00,
                 "data_venda":"%s","forma_pagamento":"avista"}"""
                .formatted(veiculoId, cliente.getId(), vendedor, LocalDate.now(clock));
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    private Funcionario vendedor(String nome, String cpf) {
        Funcionario f = new Funcionario();
        f.setNome(nome);
        f.setCpf(cpf);
        f.setTelefone("34999990000");
        f.setCargo(Cargo.VENDEDOR);
        f.setComissao(new BigDecimal("1.50"));
        f.setStatus(StatusFuncionario.ATIVO);
        f.setDataAdmissao(LocalDate.of(2025, 1, 1));
        return funcionarioRepository.save(f);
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

    private Veiculo veiculoDisponivel(String placa) {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setPlaca(placa);
        v.setStatus(StatusVeiculo.DISPONIVEL);
        return veiculoRepository.save(v);
    }

    private Venda venda(Funcionario vendedor, String placa) {
        Veiculo v = veiculoDisponivel(placa);
        v.setStatus(StatusVeiculo.VENDIDO);
        veiculoRepository.save(v);

        Venda venda = new Venda();
        venda.setVeiculo(v);
        venda.setCliente(cliente);
        venda.setVendedor(vendedor);
        venda.setFormaPagamento(FormaPagamentoVenda.AVISTA);
        venda.setValorVenda(new BigDecimal("95000.00"));
        venda.setDataVenda(LocalDate.of(2026, 9, 10));
        return vendaRepository.save(venda);
    }

    // ---- vendedor pelo vendedor_id ----

    private String corpoVendaPorId(Long veiculoId, Long vendedorId, String nome) {
        return """
                {"veiculo_id":%d,"cliente_id":%d,"vendedor_id":%d,%s"valor_venda":100000.00,
                 "data_venda":"%s","forma_pagamento":"avista"}"""
                .formatted(veiculoId, cliente.getId(), vendedorId, nome == null ? "" : "\"vendedor\":\"" + nome + "\",",
                        LocalDate.now(clock));
    }

    // Com homonimos, o vendedor_id resolve o que o nome nao resolve.
    @Test
    void admin_comVendedorIdDeHomonimo_201NoVendedorCerto() throws Exception {
        Funcionario outroAlan = vendedor("Alan Ferreira", "44444444444");
        Long veiculoId = veiculoDisponivel("KKK0011").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVendaPorId(veiculoId, outroAlan.getId(), null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.vendedor_id").value(outroAlan.getId().intValue()))
                .andExpect(jsonPath("$.venda.vendedor").value("Alan Ferreira"));

        assertThat(jdbc.queryForObject("SELECT vendedor_id FROM vendas WHERE veiculo_id = ?", Long.class, veiculoId))
                .isEqualTo(outroAlan.getId());
    }

    @Test
    void admin_vendedorIdTemPrioridadeSobreONome() throws Exception {
        Funcionario beatriz = funcionarioRepository.findAll().stream()
                .filter(f -> f.getNome().equals("Beatriz Ramos")).findFirst().orElseThrow();
        Long veiculoId = veiculoDisponivel("LLL0012").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVendaPorId(veiculoId, beatriz.getId(), "Alan Ferreira")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.vendedor").value("Beatriz Ramos"));
    }

    @Test
    void admin_vendedorIdDeQuemNaoEVendedorAtivo_422NoCampoVendedorId() throws Exception {
        Funcionario desligado = vendedor("Vendedor Desligado", "55555555555");
        desligado.setStatus(StatusFuncionario.INATIVO);
        funcionarioRepository.save(desligado);
        Long veiculoId = veiculoDisponivel("MMM0013").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVendaPorId(veiculoId, desligado.getId(), null)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor_id").value("Selecione um vendedor ativo cadastrado."));
    }

    @Test
    void admin_semVendedorNemVendedorId_422() throws Exception {
        Long veiculoId = veiculoDisponivel("NNN0014").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"veiculo_id":%d,"cliente_id":%d,"valor_venda":100000.00,"data_venda":"%s",
                                 "forma_pagamento":"avista"}""".formatted(veiculoId, cliente.getId(), LocalDate.now(clock))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("O vendedor é obrigatório"));
    }

    // O vendedor logado registra em nome proprio e nao precisa mandar vendedor nem vendedor_id.
    @Test
    void vendedorLogado_semVendedorNoCorpo_201NoProprioNome() throws Exception {
        Long veiculoId = veiculoDisponivel("PPP0015").getId();

        mockMvc.perform(post("/api/vendas").session(login("alan@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"veiculo_id":%d,"cliente_id":%d,"valor_venda":100000.00,"data_venda":"%s",
                                 "forma_pagamento":"avista"}""".formatted(veiculoId, cliente.getId(), LocalDate.now(clock))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.vendedor").value("Alan Ferreira"));
    }
}
