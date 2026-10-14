package br.com.autosystem.cliente;

import br.com.autosystem.commons.Fuso;
import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.dto.ClienteRequest;
import br.com.autosystem.cliente.dto.ClienteResponse;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.VendaService;
import br.com.autosystem.venda.dto.VendaRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Integracao (Postgres real): busca por CPF com mascara e os campos derivados do cliente
// (compras, total_gasto, ultima_compra) via LEFT JOIN em vendas.
class ClienteServiceIntegrationTest extends IntegracaoTest {

    @Autowired
    ClienteService service;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    VendaService vendaService;

    private Long veiculo(String preco) {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal(preco));
        v.setStatus(StatusVeiculo.DISPONIVEL);
        return veiculoRepository.save(v).getId();
    }

    @Test
    void listar_porCpfComMascara_encontraOCliente() {
        service.cadastrar(new ClienteRequest("Ana Souza", "482.113.900-27", "(34) 99999-0000", "ana@x.com"));

        assertThat(service.listar("482.113.900-27")).hasSize(1);
        assertThat(service.listar("48211390027")).hasSize(1);
    }

    @Test
    void clienteSemVenda_temDerivadosZerados() {
        var cliente = service.cadastrar(new ClienteRequest("Bruno Lima", "52998224725", "(34) 90000-0000", null));

        ClienteResponse resp = service.buscarPorId(cliente.id());

        assertThat(resp.compras()).isZero();
        assertThat(resp.totalGasto()).isEqualByComparingTo("0.00");
        assertThat(resp.ultimaCompra()).isNull();
    }

    @Test
    void clienteComVendas_agregaComprasTotalEUltimaCompra() {
        vendedorAtivo("Alan Ferreira");
        var cliente = service.cadastrar(new ClienteRequest("Ana Souza", "482.113.900-27", "(34) 99999-0000", null));
        vendaService.registrar(new VendaRequest(veiculo("100000.00"), cliente.id(), null, "Alan Ferreira",
                new BigDecimal("95000.00"), LocalDate.now(Fuso.PADRAO).minusDays(7), FormaPagamentoVenda.AVISTA, null, null, null));
        vendaService.registrar(new VendaRequest(veiculo("80000.00"), cliente.id(), null, "Alan Ferreira",
                new BigDecimal("78000.00"), LocalDate.now(Fuso.PADRAO), FormaPagamentoVenda.AVISTA, null, null, null));

        ClienteResponse resp = service.buscarPorId(cliente.id());

        assertThat(resp.compras()).isEqualTo(2);
        assertThat(resp.totalGasto()).isEqualByComparingTo("173000.00");
        assertThat(resp.ultimaCompra()).isEqualTo(LocalDate.now(Fuso.PADRAO));

        // e aparece na listagem inteira com os mesmos derivados
        List<ClienteResponse> lista = service.listar(null);
        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).compras()).isEqualTo(2);
    }

    @Test
    void buscarPorId_inexistente_lancaEntityNotFound() {
        assertThatThrownBy(() -> service.buscarPorId(999L)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void busca_trataCuringaDeLikeComoLiteral() {
        service.cadastrar(new ClienteRequest("Ana Souza", "482.113.900-27", "(34) 99999-0000", "ana@x.com"));
        service.cadastrar(new ClienteRequest("Bruno Lima", "529.982.247-25", "(34) 90000-0000", "bruno@y.com"));

        // '%' e '_' sao literais, nao curingas -> nao casam todo mundo.
        assertThat(service.listar("%")).isEmpty();
        assertThat(service.listar("_")).isEmpty();
    }

    @Test
    void atualizar_alteraCampos_eMantemDerivados() {
        var cliente = service.cadastrar(new ClienteRequest("Ana", "482.113.900-27", "(34) 99999-0000", "ana@x.com"));

        ClienteResponse resp = service.atualizar(cliente.id(),
                new ClienteRequest("Ana Souza", "482.113.900-27", "(34) 90000-0000", "NOVA@X.com"));

        assertThat(resp.nome()).isEqualTo("Ana Souza");
        assertThat(resp.email()).isEqualTo("nova@x.com");
        assertThat(resp.compras()).isZero();
    }
}
