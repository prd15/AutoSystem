package br.com.autosystem.indicador;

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
import br.com.autosystem.venda.Venda;
import br.com.autosystem.venda.VendaRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Card 116: os indicadores escopam as vendas do vendedor por vendedor_id, nao pelo nome. Dois
// "Alan Ferreira" sao pessoas diferentes e renomear um funcionario nao muda os numeros dele.
// Filtro de seguranca LIGADO, como no VendaEscopoVendedorContratoTest.
@AutoConfigureMockMvc
class IndicadorEscopoVendedorContratoTest extends IntegracaoTest {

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
    @Autowired
    Clock clock;

    private Cliente cliente;
    private Funcionario alan;

    // Dois homonimos com uma venda cada (valores diferentes, para a soma indevida aparecer),
    // uma venda orfa (vendedor_id nulo) e um veiculo em estoque.
    @BeforeEach
    void seed() {
        alan = vendedor("Alan Ferreira", "11111111111");
        Funcionario sosia = vendedor("Alan Ferreira", "22222222222");

        conta("alan@autosystem.com.br", Perfil.VENDEDOR, alan.getId());
        conta("sosia@autosystem.com.br", Perfil.VENDEDOR, sosia.getId());
        conta("semvinculo@autosystem.com.br", Perfil.VENDEDOR, null);
        conta("admin@autosystem.com.br", Perfil.ADMIN, null);
        conta("gerente@autosystem.com.br", Perfil.GERENTE, null);

        cliente = new Cliente();
        cliente.setNome("Cliente X");
        cliente.setCpf("52998224725");
        cliente.setTelefone("34999990000");
        clienteRepository.save(cliente);

        veiculoRepository.save(veiculo("EST0001", StatusVeiculo.DISPONIVEL));

        venda(alan, "Alan Ferreira", "AAA0001", "100000.00");
        venda(sosia, "Alan Ferreira", "SOS0002", "50000.00");
        venda(null, "Alan Ferreira", "ORF0003", "70000.00");
    }

    @Test
    void homonimos_cadaUmVeSoOsPropriosNumeros() throws Exception {
        mockMvc.perform(get("/api/indicadores").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendas_no_mes").value(1))
                .andExpect(jsonPath("$.faturamento_mes").value(100000.00));

        mockMvc.perform(get("/api/indicadores").session(login("sosia@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendas_no_mes").value(1))
                .andExpect(jsonPath("$.faturamento_mes").value(50000.00));
    }

    @Test
    void homonimos_faturamentoMensal_cadaUmVeSoOProprio() throws Exception {
        mockMvc.perform(get("/api/indicadores/faturamento-mensal?meses=1").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vendas").value(1))
                .andExpect(jsonPath("$[0].faturamento").value(100000.00));

        mockMvc.perform(get("/api/indicadores/faturamento-mensal?meses=1").session(login("sosia@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].vendas").value(1))
                .andExpect(jsonPath("$[0].faturamento").value(50000.00));
    }

    @Test
    void vendedorRenomeado_continuaComOsMesmosNumeros() throws Exception {
        alan.setNome("Alan Ferreira de Souza");
        funcionarioRepository.save(alan);

        mockMvc.perform(get("/api/indicadores").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendas_no_mes").value(1))
                .andExpect(jsonPath("$.faturamento_mes").value(100000.00));
        mockMvc.perform(get("/api/indicadores/faturamento-mensal?meses=1").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].vendas").value(1));
    }

    // Vendedor sem funcionario vinculado nao enxerga venda nenhuma, nem a orfa; o estoque e da loja.
    @Test
    void vendedorSemVinculo_naoVeVendas_masVeOEstoque() throws Exception {
        mockMvc.perform(get("/api/indicadores").session(login("semvinculo@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendas_no_mes").value(0))
                .andExpect(jsonPath("$.faturamento_mes").value(0))
                .andExpect(jsonPath("$.veiculos_em_estoque").value(1));
        mockMvc.perform(get("/api/indicadores/faturamento-mensal?meses=1").session(login("semvinculo@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].vendas").value(0));
    }

    // Admin e gerente veem a loja inteira, inclusive a venda orfa.
    @Test
    void adminEGerente_veemALojaInteira() throws Exception {
        for (String email : new String[]{"admin@autosystem.com.br", "gerente@autosystem.com.br"}) {
            mockMvc.perform(get("/api/indicadores").session(login(email)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.vendas_no_mes").value(3))
                    .andExpect(jsonPath("$.faturamento_mes").value(220000.00));
            mockMvc.perform(get("/api/indicadores/faturamento-mensal?meses=1").session(login(email)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].vendas").value(3));
        }
    }

    // O estoque nunca e escopado: vendedor ve o mesmo estoque que o admin.
    @Test
    void estoque_eSempreDaLoja() throws Exception {
        mockMvc.perform(get("/api/indicadores").session(login("alan@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.veiculos_em_estoque").value(1))
                .andExpect(jsonPath("$.disponiveis").value(1))
                .andExpect(jsonPath("$.valor_estoque").value(100000.00));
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

    private Veiculo veiculo(String placa, StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setPlaca(placa);
        v.setStatus(status);
        return v;
    }

    // vendedorDaVenda nulo = venda orfa (vendedor_id nulo), com o texto do vendedor preenchido.
    private void venda(Funcionario vendedorDaVenda, String nomeVendedor, String placa, String valor) {
        Veiculo v = veiculoRepository.save(veiculo(placa, StatusVeiculo.VENDIDO));
        Venda venda = new Venda();
        venda.setVeiculo(v);
        venda.setCliente(cliente);
        venda.setVendedor(nomeVendedor);
        venda.setVendedorId(vendedorDaVenda != null ? vendedorDaVenda.getId() : null);
        venda.setValorVenda(new BigDecimal(valor));
        // "Hoje" do mesmo Clock do servico, para o teste nao virar o mes perto da meia-noite.
        venda.setDataVenda(LocalDate.now(clock));
        vendaRepository.save(venda);
    }
}
