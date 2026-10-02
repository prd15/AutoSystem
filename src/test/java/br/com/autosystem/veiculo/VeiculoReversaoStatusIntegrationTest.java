package br.com.autosystem.veiculo;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.VendaService;
import br.com.autosystem.venda.dto.VendaRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Ponta a ponta: um veiculo com venda registrada nao volta ao estoque (PUT para 'disponivel' -> 409),
// e o status permanece 'vendido' (para os indicadores continuarem corretos).
@AutoConfigureMockMvc(addFilters = false)
class VeiculoReversaoStatusIntegrationTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    VendaService vendaService;

    private Long novoVeiculoDisponivel() {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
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
    void put_veiculoComVenda_paraDisponivel_retorna409_eMantemVendido() throws Exception {
        vendedorAtivo("Alan Ferreira");
        Long veiculoId = novoVeiculoDisponivel();
        Long clienteId = novoCliente();
        vendaService.registrar(new VendaRequest(veiculoId, clienteId, null, "Alan Ferreira",
                new BigDecimal("95000.00"), LocalDate.now(), FormaPagamentoVenda.AVISTA, null, null));

        String corpo = "{\"marca\":\"Honda\",\"modelo\":\"Civic\",\"ano\":2022,\"cor\":\"Prata\","
                + "\"quilometragem\":1000,\"preco\":100000.00,\"placa\":\"\",\"status\":\"disponivel\"}";

        mockMvc.perform(put("/api/veiculos/{id}", veiculoId).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro")
                        .value("Este veículo possui uma venda registrada e não pode voltar ao estoque."));

        assertThat(veiculoRepository.findById(veiculoId).orElseThrow().getStatus())
                .isEqualTo(StatusVeiculo.VENDIDO);
    }
}
