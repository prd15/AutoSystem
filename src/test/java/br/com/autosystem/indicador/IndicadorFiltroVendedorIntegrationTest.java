package br.com.autosystem.indicador;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.indicador.dto.IndicadoresResponse;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.Venda;
import br.com.autosystem.venda.VendaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Filtra-vendedor nos indicadores: as métricas de vendas contam só as do vendedor; o estoque
// continua da loja inteira.
class IndicadorFiltroVendedorIntegrationTest extends IntegracaoTest {

    @Autowired
    IndicadorService service;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    VendaRepository vendaRepository;

    private Cliente cliente;
    private final Map<String, Funcionario> vendedores = new HashMap<>();

    @BeforeEach
    void seed() {
        cliente = new Cliente();
        cliente.setNome("Cliente X");
        cliente.setCpf("52998224725");
        cliente.setTelefone("34999990000");
        clienteRepository.save(cliente);

        // Um veiculo disponivel (compõe o estoque, não as vendas).
        Veiculo disp = veiculo("EST0001", StatusVeiculo.DISPONIVEL);
        veiculoRepository.save(disp);

        LocalDate hoje = LocalDate.now();
        venda("Ana Souza", "AAA0001", hoje);
        venda("Ana Souza", "AAA0002", hoje);
        venda("Bruno Lima", "BBB0003", hoje);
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

    private void venda(String vendedor, String placa, LocalDate data) {
        Veiculo v = veiculoRepository.save(veiculo(placa, StatusVeiculo.VENDIDO));
        Venda venda = new Venda();
        venda.setVeiculo(v);
        venda.setCliente(cliente);
        venda.setVendedor(vendedores.computeIfAbsent(vendedor, this::vendedorAtivoEntidade));
        venda.setFormaPagamento(FormaPagamentoVenda.AVISTA);
        venda.setValorVenda(new BigDecimal("95000.00"));
        venda.setDataVenda(data);
        vendaRepository.save(venda);
    }

    @Test
    void semFiltro_contaTodasAsVendasDoMes() {
        IndicadoresResponse r = service.indicadores(null);
        assertThat(r.vendasNoMes()).isEqualTo(3);
    }

    @Test
    void comFiltroDeVendedor_contaSoAsDele_masEstoqueContinuaDaLoja() {
        IndicadoresResponse r = service.indicadores("Ana Souza");
        assertThat(r.vendasNoMes()).isEqualTo(2);
        assertThat(r.faturamentoMes()).isEqualByComparingTo("190000.00");
        // Estoque não é filtrado por vendedor: o veiculo disponivel continua contando.
        assertThat(r.veiculosEmEstoque()).isEqualTo(1);
        assertThat(r.disponiveis()).isEqualTo(1);
    }

    @Test
    void faturamentoMensal_comFiltro_contaSoAsDoVendedor() {
        var serie = service.faturamentoMensal(1, "Ana Souza");
        assertThat(serie).hasSize(1);
        assertThat(serie.get(0).vendas()).isEqualTo(2);
    }
}
