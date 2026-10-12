package br.com.autosystem.venda;

import br.com.autosystem.commons.Fuso;
import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.configuracao.Configuracao;
import br.com.autosystem.configuracao.ConfiguracaoRepository;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP do POST /api/vendas quanto ao desconto (controller -> service -> handler -> JSON)
// no Postgres real: status 422, formato { erro, campos } com a chave em snake_case, data yyyy-mm-dd.
@AutoConfigureMockMvc(addFilters = false)
class VendaDescontoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    ConfiguracaoRepository configuracaoRepository;

    private Long veiculoDe100k() {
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

    @BeforeEach
    void vendedorDoCorpo() {
        vendedorAtivo("Alan Ferreira");
        limiteDescontoConfigurado("10.00");
    }

    // configuracoes e registro unico e nao e truncada entre os testes: sempre deixo explicito
    // qual teto vale no teste, porque a venda agora le esse valor.
    private void limiteDescontoConfigurado(String percentual) {
        Configuracao c = configuracaoRepository.findTopByOrderByIdAsc().orElseThrow();
        c.setLimiteDesconto(new BigDecimal(percentual));
        configuracaoRepository.save(c);
    }

    private Long novoCliente() {
        Cliente c = new Cliente();
        c.setNome("Ana Souza");
        c.setCpf("52998224725");
        c.setTelefone("34999990000");
        return clienteRepository.save(c).getId();
    }

    private String corpo(Long veiculoId, Long clienteId, String valorVenda, String forma) {
        return """
                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"Alan Ferreira",\
                "valor_venda":%s,"data_venda":"%s","forma_pagamento":"%s"}"""
                .formatted(veiculoId, clienteId, valorVenda, LocalDate.now(Fuso.PADRAO), forma);
    }

    @Test
    void descontoEmFormaNaoAVista_retorna422_comCampoValorVendaEmSnakeCase() throws Exception {
        Long veiculoId = veiculoDe100k();
        Long clienteId = novoCliente();

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculoId, clienteId, "95000.00", "financiamento")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").exists())
                .andExpect(jsonPath("$.campos.valor_venda").value("Desconto é permitido somente em vendas à vista."));
    }

    @Test
    void descontoAcimaDe10PorCento_retorna422() throws Exception {
        Long veiculoId = veiculoDe100k();
        Long clienteId = novoCliente();

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculoId, clienteId, "85000.00", "avista")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_venda")
                        .value("O desconto de 15,00% ultrapassa o limite permitido de 10,00%."));
    }

    @Test
    void vendaAVistaDentroDoLimite_retorna201_comCamposSnakeCase_eDataIso() throws Exception {
        Long veiculoId = veiculoDe100k();
        Long clienteId = novoCliente();

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculoId, clienteId, "95000.00", "avista")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.valor_venda").exists())
                .andExpect(jsonPath("$.venda.data_venda").value(LocalDate.now(Fuso.PADRAO).toString()));
    }

    // Ponta a ponta do card #107: o teto da venda vem de configuracoes.comercial.limite_desconto.
    @Test
    void comLimiteConfiguradoEm5_descontoDe8PorCento_retorna422() throws Exception {
        limiteDescontoConfigurado("5.00");
        Long veiculoId = veiculoDe100k();
        Long clienteId = novoCliente();

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculoId, clienteId, "92000.00", "avista")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_venda")
                        .value("O desconto de 8,00% ultrapassa o limite permitido de 5,00%."));
    }

    @Test
    void comLimiteConfiguradoEm5_descontoDe4PorCento_retorna201() throws Exception {
        limiteDescontoConfigurado("5.00");
        Long veiculoId = veiculoDe100k();
        Long clienteId = novoCliente();

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(veiculoId, clienteId, "96000.00", "avista")))
                .andExpect(status().isCreated());
    }
}
