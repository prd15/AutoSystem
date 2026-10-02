package br.com.autosystem.indicador;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.indicador.dto.IndicadoresResponse;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.Venda;
import br.com.autosystem.venda.VendaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// Filtra-vendedor nos indicadores: as métricas de vendas contam só as do vendedor (por
// vendedor_id, card 116); o estoque continua da loja inteira. O caminho HTTP, com homonimos e
// renomeacao, esta no IndicadorEscopoVendedorContratoTest.
class IndicadorFiltroVendedorIntegrationTest extends IntegracaoTest {

    @Autowired
    IndicadorService service;
    // "Hoje" do mesmo Clock (America/Sao_Paulo) do servico: com LocalDate.now() do sistema, o
    // teste vira o mes antes do servico perto da meia-noite do ultimo dia.
    @Autowired
    Clock clock;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    VendaRepository vendaRepository;

    private Cliente cliente;
    private Funcionario ana;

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

        ana = vendedorAtivoEntidade("Ana Souza");
        Funcionario bruno = vendedorAtivoEntidade("Bruno Lima");

        LocalDate hoje = LocalDate.now(clock);
        venda(ana, "AAA0001", hoje);
        venda(ana, "AAA0002", hoje);
        venda(bruno, "BBB0003", hoje);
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

    private void venda(Funcionario vendedor, String placa, LocalDate data) {
        Veiculo v = veiculoRepository.save(veiculo(placa, StatusVeiculo.VENDIDO));
        Venda venda = new Venda();
        venda.setVeiculo(v);
        venda.setCliente(cliente);
        venda.setVendedor(vendedor);
        venda.setFormaPagamento(FormaPagamentoVenda.AVISTA);
        venda.setValorVenda(new BigDecimal("95000.00"));
        venda.setDataVenda(data);
        vendaRepository.save(venda);
    }

    @Test
    void semFiltro_contaTodasAsVendasDoMes() {
        IndicadoresResponse r = service.indicadores(EscopoVendas.todas());
        assertThat(r.vendasNoMes()).isEqualTo(3);
    }

    @Test
    void comFiltroDeVendedor_contaSoAsDele_masEstoqueContinuaDaLoja() {
        IndicadoresResponse r = service.indicadores(EscopoVendas.vinculado(ana.getId(), ana.getNome()));
        assertThat(r.vendasNoMes()).isEqualTo(2);
        assertThat(r.faturamentoMes()).isEqualByComparingTo("190000.00");
        // Estoque não é filtrado por vendedor: o veiculo disponivel continua contando.
        assertThat(r.veiculosEmEstoque()).isEqualTo(1);
        assertThat(r.disponiveis()).isEqualTo(1);
    }

    @Test
    void faturamentoMensal_comFiltro_contaSoAsDoVendedor() {
        var serie = service.faturamentoMensal(1, EscopoVendas.vinculado(ana.getId(), ana.getNome()));
        assertThat(serie).hasSize(1);
        assertThat(serie.get(0).vendas()).isEqualTo(2);
    }

    @Test
    void semVinculo_naoContaVendaNenhuma() {
        IndicadoresResponse r = service.indicadores(EscopoVendas.semVinculo());
        assertThat(r.vendasNoMes()).isZero();
        assertThat(r.faturamentoMes()).isEqualByComparingTo("0");
        assertThat(service.faturamentoMensal(1, EscopoVendas.semVinculo()).get(0).vendas()).isZero();
    }
}
