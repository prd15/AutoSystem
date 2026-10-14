package br.com.autosystem.venda;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.dto.VendaRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Valida a transacao de venda de ponta a ponta no Postgres real.
class VendaServiceIntegrationTest extends IntegracaoTest {

    @Autowired
    VendaService vendaService;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    VendaRepository vendaRepository;

    private Long novoVeiculo() {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2021);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setStatus(StatusVeiculo.DISPONIVEL);
        return veiculoRepository.save(v).getId();
    }

    private Long novoCliente() {
        Cliente c = new Cliente();
        c.setNome("Ana Souza");
        c.setCpf("52998224725");
        c.setTelefone("34999990000");
        return clienteRepository.save(c).getId();
    }

    @Test
    void registrar_persisteVenda_eMudaVeiculoParaVendido() {
        vendedorAtivo("Alan Ferreira");
        Long veiculoId = novoVeiculo();
        Long clienteId = novoCliente();

        var resp = vendaService.registrar(
                new VendaRequest(veiculoId, clienteId, null, "Alan Ferreira", new BigDecimal("95000.00"),
                        LocalDate.now(), FormaPagamentoVenda.AVISTA, null, null, null)).venda().resumo();

        assertThat(resp.id()).isNotNull();
        assertThat(resp.diferenca()).isEqualByComparingTo("-5000.00"); // desconto: valor_venda - preco
        assertThat(resp.veiculo().marca()).isEqualTo("Honda");
        assertThat(resp.cliente().nome()).isEqualTo("Ana Souza");
        assertThat(veiculoRepository.findById(veiculoId).orElseThrow().getStatus())
                .isEqualTo(StatusVeiculo.VENDIDO);
        assertThat(vendaRepository.count()).isEqualTo(1);
    }

    @Test
    void registrar_veiculoJaVendido_naoRegistraSegundaVenda() {
        // Só a primeira venda chega a resolver o vendedor; a segunda para antes, no veiculo vendido.
        vendedorAtivo("Alan");
        Long veiculoId = novoVeiculo();
        Long clienteId = novoCliente();
        vendaService.registrar(
                new VendaRequest(veiculoId, clienteId, null, "Alan", new BigDecimal("95000.00"),
                        LocalDate.now(), FormaPagamentoVenda.AVISTA, null, null, null));

        assertThatThrownBy(() -> vendaService.registrar(
                new VendaRequest(veiculoId, clienteId, null, "Bruna", new BigDecimal("90000.00"),
                        LocalDate.now(), FormaPagamentoVenda.AVISTA, null, null, null)))
                .isInstanceOf(BusinessException.class);

        assertThat(vendaRepository.count()).isEqualTo(1);
    }

    // Duas vendas simultaneas do mesmo veiculo: a linha do veiculo e travada, entao uma grava e a
    // outra recebe o 409 de regra ("ja foi vendido"), sem venda nem lancamento em dobro.
    @Test
    void registrar_duasVendasSimultaneasDoMesmoVeiculo_soUmaGrava() throws Exception {
        vendedorAtivo("Alan Ferreira");
        Long veiculoId = novoVeiculo();
        Long clienteId = novoCliente();
        CountDownLatch largada = new CountDownLatch(1);
        Callable<Object> venda = () -> {
            largada.await();
            try {
                return vendaService.registrar(new VendaRequest(veiculoId, clienteId, null, "Alan Ferreira",
                        new BigDecimal("100000.00"), LocalDate.now(), FormaPagamentoVenda.AVISTA, null, null, null));
            } catch (BusinessException e) {
                return e;
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Object>> resultados = new ArrayList<>();
            resultados.add(pool.submit(venda));
            resultados.add(pool.submit(venda));
            largada.countDown();
            List<Object> fim = new ArrayList<>();
            for (Future<Object> r : resultados) {
                fim.add(r.get());
            }
            assertThat(fim).filteredOn(BusinessException.class::isInstance).hasSize(1)
                    .first().extracting(o -> ((BusinessException) o).getMessage()).isEqualTo("Este veículo já foi vendido.");
        } finally {
            pool.shutdownNow();
        }
        assertThat(vendaRepository.count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lancamentos WHERE categoria = 'venda'", Long.class))
                .isEqualTo(1);
    }
}
