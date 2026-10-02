package br.com.autosystem.financeiro;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.FormaPagamentoVenda;
import br.com.autosystem.venda.Venda;
import br.com.autosystem.venda.VendaRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/lancamentos (card C1): CRUD, filtros, quitar e as regras de venda_id.
@AutoConfigureMockMvc(addFilters = false)
class LancamentoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    LancamentoRepository lancamentoRepository;
    @Autowired
    VeiculoRepository veiculoRepository;
    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    VendaRepository vendaRepository;

    private String corpo(String tipo, String categoria, String descricao, String valor,
                         String data, String status, String forma) {
        String formaJson = forma == null ? "null" : "\"" + forma + "\"";
        return """
                {"tipo":"%s","categoria":"%s","descricao":"%s","valor":%s,"data":"%s","status":"%s","forma":%s,"veiculo_id":null}
                """.formatted(tipo, categoria, descricao, valor, data, status, formaJson);
    }

    @Test
    void post_criaPendente_retorna201_dataEhVencimento_semForma() throws Exception {
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("saida", "impostos", "Impostos", "3200.00", "2026-09-20", "pendente", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.tipo").value("saida"))
                .andExpect(jsonPath("$.categoria").value("impostos"))
                .andExpect(jsonPath("$.data").value("2026-09-20"))
                .andExpect(jsonPath("$.status").value("pendente"))
                .andExpect(jsonPath("$.forma").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.vendedor").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void post_criaPago_retorna201_comForma() throws Exception {
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("entrada", "venda", "Sinal", "5000.00", "2026-09-10", "pago", "pix")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("pago"))
                .andExpect(jsonPath("$.forma").value("pix"))
                .andExpect(jsonPath("$.data").value("2026-09-10"));
    }

    @Test
    void post_pagoSemForma_retorna422ComCampoForma() throws Exception {
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("entrada", "venda", "Sinal", "5000.00", "2026-09-10", "pago", null)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.forma").value("Informe como foi pago."));
    }

    @Test
    void post_categoriaIncompativelComTipo_retorna422() throws Exception {
        // 'compra_veiculo' é categoria de saída; com tipo entrada é incompatível.
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("entrada", "compra_veiculo", "X", "100.00", "2026-09-10", "pendente", null)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.categoria").value("Categoria incompatível com o tipo do lançamento."));
    }

    @Test
    void post_semDescricao_retorna422() throws Exception {
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("saida", "marketing", "", "100.00", "2026-09-10", "pendente", null)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.descricao").value("Descreva o lançamento."));
    }

    @Test
    void get_filtraPorStatusAtrasado() throws Exception {
        criar("saida", "oficina", "Vencida", "750.00", "2020-01-01", "pendente", null);   // atrasado
        criar("saida", "marketing", "Paga", "300.00", "2026-09-10", "pago", "cartao");     // pago
        criar("entrada", "venda", "A receber", "900.00", "2999-01-01", "pendente", null);  // pendente futuro

        mockMvc.perform(get("/api/lancamentos").param("status", "atrasado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].descricao").value("Vencida"));
    }

    @Test
    void get_filtraPorBuscaNoRotuloDaCategoria() throws Exception {
        criar("saida", "marketing", "Campanha", "300.00", "2026-09-10", "pago", "cartao");
        criar("saida", "impostos", "DARF", "300.00", "2026-09-10", "pago", "boleto");

        // "marketing" casa o rótulo da categoria (ROTULO) do primeiro.
        mockMvc.perform(get("/api/lancamentos").param("busca", "marketing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].descricao").value("Campanha"));
    }

    @Test
    void put_atualiza() throws Exception {
        long id = criar("saida", "marketing", "Antigo", "300.00", "2026-09-10", "pendente", null);

        mockMvc.perform(put("/api/lancamentos/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("saida", "marketing", "Novo", "500.00", "2026-09-15", "pendente", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Novo"))
                .andExpect(jsonPath("$.valor").value(500.00));
    }

    @Test
    void patch_quitar_marcaPago() throws Exception {
        long id = criar("saida", "impostos", "Impostos", "3200.00", "2999-01-01", "pendente", null);

        mockMvc.perform(patch("/api/lancamentos/{id}/quitar", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"forma":"pix"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("pago"))
                .andExpect(jsonPath("$.forma").value("pix"));
    }

    @Test
    void delete_manual_retorna204() throws Exception {
        long id = criar("saida", "marketing", "Removivel", "100.00", "2026-09-10", "pago", "pix");
        mockMvc.perform(delete("/api/lancamentos/{id}", id)).andExpect(status().isNoContent());
    }

    @Test
    void delete_geradoPorVenda_retorna409() throws Exception {
        Long vendaId = seedVenda();
        Lancamento comissao = new Lancamento();
        comissao.setTipo(TipoLancamento.SAIDA);
        comissao.setCategoria(CategoriaLancamento.COMISSAO);
        comissao.setDescricao("Comissão da venda");
        comissao.setValor(new BigDecimal("1500.00"));
        comissao.setVencimento(LocalDate.of(2026, 9, 30));
        comissao.setStatus(StatusLancamento.PENDENTE);
        comissao.setVendaId(vendaId);
        long id = lancamentoRepository.save(comissao).getId();

        mockMvc.perform(delete("/api/lancamentos/{id}", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value(
                        "Este lançamento foi gerado por uma venda. Para removê-lo, a venda precisaria ser cancelada."));
    }

    @Test
    void delete_inexistente_retorna404() throws Exception {
        mockMvc.perform(delete("/api/lancamentos/{id}", 999)).andExpect(status().isNotFound());
    }

    private long criar(String tipo, String categoria, String descricao, String valor,
                       String data, String status, String forma) throws Exception {
        String resp = mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo(tipo, categoria, descricao, valor, data, status, forma)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(resp, "$.id")).longValue();
    }

    private Long seedVenda() {
        Veiculo v = new Veiculo();
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setPlaca("VEN0001");
        v.setStatus(StatusVeiculo.VENDIDO);
        v = veiculoRepository.save(v);

        Cliente c = new Cliente();
        c.setNome("Cliente X");
        c.setCpf("52998224725");
        c.setTelefone("34999990000");
        c = clienteRepository.save(c);

        Venda venda = new Venda();
        venda.setVeiculo(v);
        venda.setCliente(c);
        venda.setVendedor(vendedorAtivoEntidade("Alan Ferreira"));
        venda.setFormaPagamento(FormaPagamentoVenda.AVISTA);
        venda.setValorVenda(new BigDecimal("100000.00"));
        venda.setDataVenda(LocalDate.of(2026, 9, 10));
        return vendaRepository.save(venda).getId();
    }
}
