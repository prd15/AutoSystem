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

import static org.assertj.core.api.Assertions.assertThat;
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
        mockMvc.perform(delete("/api/lancamentos/{id}", 999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Lançamento não encontrado."));
    }

    @Test
    void put_inexistente_retorna404() throws Exception {
        mockMvc.perform(put("/api/lancamentos/{id}", 999).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("saida", "impostos", "Impostos", "3200.00", hoje(), "pendente", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Lançamento não encontrado."));
    }

    @Test
    void quitar_inexistente_retorna404() throws Exception {
        mockMvc.perform(patch("/api/lancamentos/{id}/quitar", 999).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"forma":"pix"}"""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Lançamento não encontrado."));
    }

    @Test
    void quitar_semForma_retorna422NoCampoForma() throws Exception {
        long id = criar("saida", "impostos", "Impostos", "3200.00", hoje(), "pendente", null);

        mockMvc.perform(patch("/api/lancamentos/{id}/quitar", id).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.forma").value("Informe como foi pago."));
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

    // ---- situacao, datas e quitacao ----

    private Long lancamentoDeVenda(StatusLancamento status) {
        Lancamento l = new Lancamento();
        l.setTipo(TipoLancamento.ENTRADA);
        l.setCategoria(CategoriaLancamento.VENDA);
        l.setDescricao("Venda Honda Civic");
        l.setValor(new BigDecimal("100000.00"));
        l.setVencimento(LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO));
        l.setStatus(status);
        if (status == StatusLancamento.PAGO) {
            l.setPagoEm(l.getVencimento());
            l.setForma(FormaPagamento.PIX);
        }
        l.setVendaId(seedVenda());
        return lancamentoRepository.save(l).getId();
    }

    private String hoje() {
        return LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO).toString();
    }

    // Antes passava: no gerado por venda a regra "pago tem forma" nao rodava.
    @Test
    void put_geradoPorVenda_pagoSemForma_422() throws Exception {
        Long id = lancamentoDeVenda(StatusLancamento.PENDENTE);

        mockMvc.perform(put("/api/lancamentos/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("entrada", "venda", "Venda", "1.00", hoje(), "pago", null)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.forma").value("Informe como foi pago."));

        assertThat(lancamentoRepository.findById(id).orElseThrow().getStatus()).isEqualTo(StatusLancamento.PENDENTE);
    }

    @Test
    void post_dataAntesDe2000_422() throws Exception {
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("saida", "impostos", "Impostos", "100.00", "0202-09-20", "pendente", null)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data").value("A data deve ser a partir de 01/01/2000."));
    }

    @Test
    void post_pagoComDataFutura_422_masPendenteFuturoPode() throws Exception {
        String amanha = LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO).plusDays(1).toString();

        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("saida", "impostos", "Impostos", "100.00", amanha, "pago", "pix")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data").value("Um lançamento pago não pode ter data futura."));
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("saida", "impostos", "Impostos", "100.00", amanha, "pendente", null)))
                .andExpect(status().isCreated());
    }

    // Pagamento adiantado: o dinheiro saiu hoje, entao pago_em e hoje (e nao o vencimento futuro).
    @Test
    void quitar_adiantado_pagaHoje() throws Exception {
        long id = criar("saida", "impostos", "IPVA", "4620.00", "2999-01-01", "pendente", null);

        mockMvc.perform(patch("/api/lancamentos/{id}/quitar", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"forma":"pix"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(hoje()));

        Lancamento l = lancamentoRepository.findById(id).orElseThrow();
        assertThat(l.getPagoEm().toString()).isEqualTo(hoje());
        assertThat(l.getVencimento()).isEqualTo(LocalDate.of(2999, 1, 1));   // o vencimento nao muda
    }

    @Test
    void quitar_jaPago_409_eNadaMuda() throws Exception {
        long id = criar("saida", "impostos", "Impostos", "100.00", "2026-08-31", "pago", "pix");

        mockMvc.perform(patch("/api/lancamentos/{id}/quitar", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"forma":"boleto"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este lançamento já está pago."));

        Lancamento l = lancamentoRepository.findById(id).orElseThrow();
        assertThat(l.getForma()).isEqualTo(FormaPagamento.PIX);
        assertThat(l.getPagoEm()).isEqualTo(LocalDate.of(2026, 8, 31));
    }

    @Test
    void post_comVeiculoInexistente_404() throws Exception {
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"saida","categoria":"oficina","descricao":"Revisão","valor":350.00,"data":"%s",
                                 "status":"pendente","forma":null,"veiculo_id":99999}""".formatted(hoje())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }
}
