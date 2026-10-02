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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Filtra-vendedor (card B3): com o filtro de seguranca LIGADO, o vendedor logado só vê as
// próprias vendas; admin/gerente veem todas.
@AutoConfigureMockMvc
class VendaFiltroVendedorContratoTest extends IntegracaoTest {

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

    @BeforeEach
    void seed() {
        Funcionario ana = vendedor("Ana Souza", "11111111111");
        Funcionario bruno = vendedor("Bruno Lima", "22222222222");

        conta("ana@autosystem.com.br", Perfil.VENDEDOR, ana.getId());
        conta("admin@autosystem.com.br", Perfil.ADMIN, null);

        Cliente cliente = new Cliente();
        cliente.setNome("Cliente X");
        cliente.setCpf("52998224725");
        cliente.setTelefone("34999990000");
        clienteRepository.save(cliente);

        venda(cliente, ana, "AAA0001");
        venda(cliente, ana, "AAA0002");
        venda(cliente, bruno, "BBB0003");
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

    // Vinculo por vendedor_id, como o seed faz na carga: e por ele que o escopo filtra.
    private void venda(Cliente cliente, Funcionario vendedor, String placa) {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setPlaca(placa);
        v.setStatus(StatusVeiculo.VENDIDO);
        veiculoRepository.save(v);

        Venda venda = new Venda();
        venda.setVeiculo(v);
        venda.setCliente(cliente);
        venda.setVendedor(vendedor);
        venda.setFormaPagamento(FormaPagamentoVenda.AVISTA);
        venda.setValorVenda(new BigDecimal("95000.00"));
        venda.setDataVenda(LocalDate.of(2026, 9, 10));
        vendaRepository.save(venda);
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"123456"}""".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession();
    }

    @Test
    void vendedor_veApenasAsProprias() throws Exception {
        mockMvc.perform(get("/api/vendas").session(login("ana@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].vendedor").value("Ana Souza"))
                .andExpect(jsonPath("$[1].vendedor").value("Ana Souza"));
    }

    @Test
    void admin_veTodas() throws Exception {
        mockMvc.perform(get("/api/vendas").session(login("admin@autosystem.com.br")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }
}
