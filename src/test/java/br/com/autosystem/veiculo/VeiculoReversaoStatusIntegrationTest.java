package br.com.autosystem.veiculo;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.VendaService;
import br.com.autosystem.venda.dto.VendaRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
// e o status permanece 'vendido' (para os indicadores continuarem corretos). E o inverso: sem venda,
// o PUT nao marca o veiculo como 'vendido' (422) e o status anterior fica no banco.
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
        return novoVeiculo(StatusVeiculo.DISPONIVEL);
    }

    private Long novoVeiculo(StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setStatus(status);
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
                new BigDecimal("95000.00"), LocalDate.now(), FormaPagamentoVenda.AVISTA, null, null, null));

        String corpo = "{\"marca\":\"Honda\",\"modelo\":\"Civic\",\"ano\":2022,\"cor\":\"Prata\","
                + "\"quilometragem\":1000,\"preco\":100000.00,\"placa\":\"\",\"status\":\"disponivel\"}";

        mockMvc.perform(put("/api/veiculos/{id}", veiculoId).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro")
                        .value("Este veículo possui uma venda registrada e não pode voltar ao estoque."));

        assertThat(veiculoRepository.findById(veiculoId).orElseThrow().getStatus())
                .isEqualTo(StatusVeiculo.VENDIDO);
    }

    @ParameterizedTest
    @EnumSource(value = StatusVeiculo.class, names = {"DISPONIVEL", "RESERVADO"})
    void put_veiculoSemVenda_paraVendido_retorna422_eMantemStatusAnterior(StatusVeiculo anterior) throws Exception {
        Long veiculoId = novoVeiculo(anterior);

        String corpo = "{\"marca\":\"Honda\",\"modelo\":\"Civic\",\"ano\":2022,\"cor\":\"Prata\","
                + "\"quilometragem\":1000,\"preco\":100000.00,\"placa\":\"\",\"status\":\"vendido\"}";

        mockMvc.perform(put("/api/veiculos/{id}", veiculoId).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status")
                        .value("Um veículo só pode ficar vendido pelo registro de uma venda."));

        assertThat(veiculoRepository.findById(veiculoId).orElseThrow().getStatus()).isEqualTo(anterior);
    }
}
