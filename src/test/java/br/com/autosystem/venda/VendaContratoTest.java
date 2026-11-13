package br.com.autosystem.venda;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.Fuso;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP do recurso vendas: consulta (lista e detalhe) e os erros de registro que nao tem
// teste HTTP proprio. As regras do registro (formas de pagamento, desconto, financiamento,
// consorcio) ficam em VendaCompletaContratoTest e nos demais *ContratoTest do pacote.
// Sem o filtro de seguranca: a matriz de acesso fica em AcessoPorRotaContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class VendaContratoTest extends IntegracaoTest {

    private static final String DATA = "\\d{4}-\\d{2}-\\d{2}";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;

    private Long veiculo() {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setPlaca("VND1A23");
        v.setStatus(StatusVeiculo.DISPONIVEL);
        return veiculoRepository.save(v).getId();
    }

    private Long cliente() {
        Cliente c = new Cliente();
        c.setNome("Ana Souza");
        c.setCpf("52998224725");
        c.setTelefone("34999990000");
        return clienteRepository.save(c).getId();
    }

    private String corpo(long veiculoId, long clienteId) {
        return """
                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"Alan Ferreira","valor_venda":100000.00,
                 "data_venda":"%s","forma_pagamento":"avista"}""".formatted(veiculoId, clienteId, LocalDate.now(Fuso.PADRAO));
    }

    private Long registrar() throws Exception {
        vendedorAtivo("Alan Ferreira");
        String json = mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content(corpo(veiculo(), cliente())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.venda.id")).longValue();
    }

    @Test
    void listar_200_comVeiculoEClienteEmbutidosEmSnakeCase() throws Exception {
        registrar();

        mockMvc.perform(get("/api/vendas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].data_venda").value(matchesPattern(DATA)))
                .andExpect(jsonPath("$[0].valor_venda").isNumber())
                .andExpect(jsonPath("$[0].forma_pagamento").value("avista"))
                .andExpect(jsonPath("$[0].diferenca").isNumber())
                .andExpect(jsonPath("$[0].vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$[0].veiculo.marca").value("Honda"))
                .andExpect(jsonPath("$[0].veiculo.preco").isNumber())
                .andExpect(jsonPath("$[0].cliente.nome").value("Ana Souza"))
                .andExpect(jsonPath("$[0].valorVenda").doesNotExist());
    }

    @Test
    void buscarPorId_200_comODetalheDaVenda() throws Exception {
        Long id = registrar();

        mockMvc.perform(get("/api/vendas/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.valor_venda").value(100000.0))
                .andExpect(jsonPath("$.veiculo.placa").value("VND1A23"))
                .andExpect(jsonPath("$.cliente.nome").value("Ana Souza"));
    }

    @Test
    void buscarPorId_inexistente_404ComErro() throws Exception {
        mockMvc.perform(get("/api/vendas/{id}", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Venda não encontrada."));
    }

    @Test
    void registrar_veiculoInexistente_404() throws Exception {
        vendedorAtivo("Alan Ferreira");

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content(corpo(999999, cliente())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }

    @Test
    void registrar_clienteInexistente_404() throws Exception {
        vendedorAtivo("Alan Ferreira");

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content(corpo(veiculo(), 999999)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Cliente não encontrado."));
    }

    @Test
    void registrar_corpoVazio_422ComChavesEmSnakeCase() throws Exception {
        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").exists())
                .andExpect(jsonPath("$.campos.veiculo_id").exists())
                .andExpect(jsonPath("$.campos.valor_venda").exists())
                .andExpect(jsonPath("$.campos.forma_pagamento").exists())
                .andExpect(jsonPath("$.campos.veiculoId").doesNotExist());
    }
}
