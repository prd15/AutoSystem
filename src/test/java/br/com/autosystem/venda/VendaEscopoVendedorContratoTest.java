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
import java.time.LocalDate;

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
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"));
    }

    @Test
    void admin_registrandoEmNomeDeOutro_retorna201ComOVendedorDoCorpo() throws Exception {
        Long veiculoId = veiculoDisponivel("DDD0004").getId();

        mockMvc.perform(post("/api/vendas").session(login("admin@autosystem.com.br")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoVenda(veiculoId, "Beatriz Ramos")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"));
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
        Funcionario sosia = vendedor("Alan Ferreira", "33333333333");
        conta("sosia@autosystem.com.br", Perfil.VENDEDOR, sosia.getId());

        mockMvc.perform(get("/api/vendas/" + vendaDoAlan).session(login("sosia@autosystem.com.br")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.erro").exists());
    }

    // E o homonimo tambem nao herda as vendas do outro na listagem.
    @Test
    void vendedorHomonimo_naoListaVendaDoOutro() throws Exception {
        Funcionario sosia = vendedor("Alan Ferreira", "33333333333");
        conta("sosia@autosystem.com.br", Perfil.VENDEDOR, sosia.getId());

        mockMvc.perform(get("/api/vendas").session(login("sosia@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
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

    private String corpoVenda(Long veiculoId, String vendedor) {
        return """
                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"%s","valor_venda":100000.00,
                 "data_venda":"%s","forma_pagamento":"avista"}"""
                .formatted(veiculoId, cliente.getId(), vendedor, LocalDate.now());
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
        venda.setVendedor(vendedor.getNome());
        venda.setVendedorId(vendedor.getId());
        venda.setValorVenda(new BigDecimal("95000.00"));
        venda.setDataVenda(LocalDate.of(2026, 9, 10));
        return vendaRepository.save(venda);
    }
}
