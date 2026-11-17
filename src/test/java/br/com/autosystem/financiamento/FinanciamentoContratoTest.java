package br.com.autosystem.financiamento;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.Fuso;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;


import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/financiamentos (card C3): cadastro com cálculo no servidor, regras do front,
// parcelas, status e simulação. Filtro de segurança desligado (escopo/perfis no *EscopoContratoTest).
@AutoConfigureMockMvc(addFilters = false)
class FinanciamentoContratoTest extends IntegracaoTest {

    // A primeira parcela fica depois de hoje e dentro do prazo das Configuracoes (30 dias).
    private static final String INICIO = LocalDate.now(Fuso.PADRAO).plusDays(10).toString();
    private static final String INICIO_TARDIO = LocalDate.now(Fuso.PADRAO).plusDays(25).toString();

    @Autowired
    MockMvc mockMvc;

    private Long cliente;
    private Long nivus;
    private Long kicks;

    @BeforeEach
    void seed() {
        vendedorAtivo("Alan Ferreira");
        cliente = jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Marina Alves Ribeiro', '52998224725', '11988124471') RETURNING id",
                Long.class);
        nivus = veiculo("SDF4J77", "Volkswagen", "Nivus Highline");
        kicks = veiculo("HJK2Q45", "Nissan", "Kicks Advance");
    }

    private Long veiculo(String placa, String marca, String modelo) {
        return jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES (?, ?, 2022, 'Branco', 21040, 112000.00, ?, 'disponivel') RETURNING id""",
                Long.class, marca, modelo, placa);
    }

    private String corpo(Long veiculoId, String valor, String entrada, String financiado, int parcelas,
                         String taxa, String status, String vendedor) {
        return """
                {"cliente_id":%d,"veiculo_id":%d,"vendedor":%s,"banco_id":%d,"valor_veiculo":%s,
                 "entrada":%s,"valor_financiado":%s,"parcelas":%d,"taxa_mensal":%s,"inicio":"%s","status":%s}
                """.formatted(cliente, veiculoId, vendedor == null ? "null" : "\"" + vendedor + "\"",
                bancoParceiro(), valor, entrada, financiado, parcelas, taxa, INICIO, status == null ? "null" : "\"" + status + "\"");
    }

    private ResultActions criar(String corpo) throws Exception {
        return mockMvc.perform(post("/api/financiamentos").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long criarNivus(String status) throws Exception {
        String resp = criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", status, "Alan Ferreira"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(resp, "$.id")).longValue();
    }

    @Test
    void post_calculaParcelaETotalNoServidor_eDevolveVeiculoEClienteEmbutidos() throws Exception {
        BigDecimal parcela = TabelaPrice.parcelaDoContrato(new BigDecimal("84500.00"), new BigDecimal("0.0189"), 48);
        BigDecimal total = TabelaPrice.totalDoContrato(parcela, 48);

        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, "Alan Ferreira"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_parcela").value(parcela.doubleValue()))
                .andExpect(jsonPath("$.valor_total_financiamento").value(total.doubleValue()))
                .andExpect(jsonPath("$.parcelas_pagas").value(0))
                .andExpect(jsonPath("$.status").value("em_analise"))        // ausente -> em análise
                .andExpect(jsonPath("$.vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$.banco_id").value(bancoParceiro()))
                .andExpect(jsonPath("$.banco").value("Banco Parceiro"))
                .andExpect(jsonPath("$.cliente_id").value(cliente))
                .andExpect(jsonPath("$.veiculo_id").value(nivus))
                .andExpect(jsonPath("$.veiculo.placa").value("SDF4J77"))
                .andExpect(jsonPath("$.veiculo.modelo").value("Nivus Highline"))
                .andExpect(jsonPath("$.cliente.nome").value("Marina Alves Ribeiro"));
    }

    // Card das instituicoes parceiras: o contrato exige um banco parceiro ativo (nao vale administradora).
    @Test
    void post_bancoInativoOuQueNaoEBanco_retorna422NoBancoId() throws Exception {
        jdbc.update("UPDATE parceiros SET ativo = FALSE WHERE id = ?", bancoParceiro());
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.banco_id")
                        .value("O banco Banco Parceiro está inativo e não pode ser usado em contratos novos."));

        Long administradora = jdbc.queryForObject(
                "INSERT INTO parceiros (nome, tipo) VALUES ('Consórcio Aurora', 'administradora') RETURNING id", Long.class);
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, null)
                .replace("\"banco_id\":" + bancoParceiro(), "\"banco_id\":" + administradora))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.banco_id").value("Selecione um banco parceiro cadastrado."));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM financiamentos", Integer.class)).isZero();
    }

    @Test
    void post_semBanco_retorna422() throws Exception {
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, null)
                .replace("\"banco_id\":" + bancoParceiro(), "\"banco_id\":null"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.banco_id").value("Selecione o banco parceiro."));
    }

    @Test
    void post_semVendedor_aceita_eDevolveVendedorNulo() throws Exception {
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", "ativo", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ativo"))
                .andExpect(jsonPath("$.vendedor_id").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.vendedor").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void post_regrasDoFront_respondem422NoCampo() throws Exception {
        criar(corpo(nivus, "109500.00", "109500.00", "0.00", 48, "0.0189", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.entrada").value("A entrada deve ser menor que o valor do veículo."));
        criar(corpo(nivus, "109500.00", "25000.00", "80000.00", 48, "0.0189", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_financiado")
                        .value("O valor financiado deve corresponder ao valor do veículo menos a entrada."));
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 30, "0.0189", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.parcelas").value("Selecione uma quantidade de parcelas válida."));
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "-0.01", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.taxa_mensal").value("A taxa mensal não pode ser negativa."));
    }

    @Test
    void post_statusInicialQuitado_retorna422() throws Exception {
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", "quitado", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status").exists());
    }

    @Test
    void post_vendedorQueNaoEhVendedorAtivo_retorna422() throws Exception {
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, "Fulano de Tal"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("Nenhum vendedor ativo com este nome."));
    }

    @Test
    void post_veiculoOuClienteInexistente_retorna404() throws Exception {
        criar(corpo(9999L, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }

    @Test
    void post_veiculoComFinanciamentoNaoCancelado_retorna409_eAposCancelarAceitaNovo() throws Exception {
        long id = criarNivus("ativo");

        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo já possui um financiamento ativo."));

        mockMvc.perform(patch("/api/financiamentos/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"cancelado"}"""))
                .andExpect(status().isOk());
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, null))
                .andExpect(status().isCreated());
    }

    @Test
    void get_listaPorInicioDecrescente() throws Exception {
        criarNivus("ativo");
        criar("""
                {"cliente_id":%d,"veiculo_id":%d,"banco_id":%d,"valor_veiculo":101900.00,"entrada":30000.00,
                 "valor_financiado":71900.00,"parcelas":36,"taxa_mensal":0.0175,"inicio":"%s"}
                """.formatted(cliente, kicks, bancoParceiro(), INICIO_TARDIO)).andExpect(status().isCreated());

        mockMvc.perform(get("/api/financiamentos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].veiculo.placa").value("HJK2Q45"))   // início mais tarde
                .andExpect(jsonPath("$[1].veiculo.placa").value("SDF4J77"));  // início mais cedo
    }

    @Test
    void patchParcela_incrementaAteQuitar_eDepoisRecusa() throws Exception {
        long id = criarNivus("ativo");
        jdbc.update("UPDATE financiamentos SET parcelas_pagas = 46 WHERE id = ?", id);

        mockMvc.perform(patch("/api/financiamentos/{id}/parcela", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parcelas_pagas").value(47))
                .andExpect(jsonPath("$.status").value("ativo"));
        mockMvc.perform(patch("/api/financiamentos/{id}/parcela", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parcelas_pagas").value(48))
                .andExpect(jsonPath("$.status").value("quitado"));
        mockMvc.perform(patch("/api/financiamentos/{id}/parcela", id))
                .andExpect(status().isConflict());
    }

    @Test
    void patchStatus_quitadoNaoSeEscolhe_eContratoFinalNaoMudaMais() throws Exception {
        long id = criarNivus("em_analise");

        mockMvc.perform(patch("/api/financiamentos/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"quitado"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status")
                        .value("O contrato só é quitado pelo pagamento da última parcela."));

        mockMvc.perform(patch("/api/financiamentos/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"cancelado"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelado"));
        mockMvc.perform(patch("/api/financiamentos/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ativo"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este contrato não pode mais mudar de status."));
    }

    @Test
    void patch_contratoInexistente_retorna404() throws Exception {
        mockMvc.perform(patch("/api/financiamentos/{id}/parcela", 9999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Financiamento não encontrado."));
        mockMvc.perform(patch("/api/financiamentos/{id}/status", 9999).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"aprovado"}"""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Financiamento não encontrado."));
    }

    @Test
    void simular_devolveAsMesmasContasDoFront_semGravar() throws Exception {
        BigDecimal parcela = TabelaPrice.parcelaDoContrato(new BigDecimal("84500.00"), new BigDecimal("0.0189"), 48);

        mockMvc.perform(post("/api/financiamentos/simular").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor_veiculo":109500.00,"entrada":25000.00,"parcelas":48,"taxa_mensal":0.0189}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financiado").value(84500.00))
                .andExpect(jsonPath("$.parcela").value(parcela.doubleValue()))
                .andExpect(jsonPath("$.total").value(TabelaPrice.totalDoContrato(parcela, 48).doubleValue()))
                .andExpect(jsonPath("$.cet_anual").isNumber())
                .andExpect(jsonPath("$.tabela.length()").value(48))
                .andExpect(jsonPath("$.tabela[0].n").value(1))
                .andExpect(jsonPath("$.tabela[47].saldo").value(0.00));

        mockMvc.perform(get("/api/financiamentos")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void simular_entradaMaiorQueValor_retorna422() throws Exception {
        mockMvc.perform(post("/api/financiamentos/simular").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor_veiculo":50000.00,"entrada":60000.00,"parcelas":48,"taxa_mensal":0.0189}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.entrada").value("A entrada deve ser menor que o valor do veículo."));
    }

    // ---- regras do contrato (varredura) ----

    private ResultActions mudarStatus(long id, String status) throws Exception {
        return mockMvc.perform(patch("/api/financiamentos/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status":"%s"}""".formatted(status)));
    }

    @Test
    void post_veiculoJaVendido_409() throws Exception {
        jdbc.update("UPDATE veiculos SET status = 'vendido' WHERE id = ?", nivus);

        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.0189", null, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo já foi vendido."));
    }

    // 1.89 em vez de 0.0189: seria 189% ao mes.
    @Test
    void post_taxaAcimaDe10PorCento_422ExplicandoAFracao() throws Exception {
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "1.89", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.taxa_mensal").value(
                        "A taxa mensal deve ser de no máximo 10% (0.10). Informe em fração: 1,89% a.m. = 0.0189."));
        criar(corpo(nivus, "109500.00", "25000.00", "84500.00", 48, "0.10", null, null))
                .andExpect(status().isCreated());
    }

    @Test
    void post_financiadoQueDariaParcelaZero_422() throws Exception {
        criar(corpo(nivus, "100.00", "99.99", "0.01", 72, "0", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_financiado")
                        .value("O valor financiado é baixo demais para esse número de parcelas."));
    }

    @Test
    void simular_taxaAcimaDe10PorCento_422() throws Exception {
        mockMvc.perform(post("/api/financiamentos/simular").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valor_veiculo":100000.00,"entrada":20000.00,"parcelas":48,"taxa_mensal":1.89}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.taxa_mensal").exists());
    }

    // Em analise ou aprovado, o dinheiro ainda nao foi liberado: parcela so depois de ativar.
    @Test
    void patchParcela_contratoEmAnaliseOuAprovado_409() throws Exception {
        long id = criarNivus("aprovado");

        mockMvc.perform(patch("/api/financiamentos/{id}/parcela", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value(
                        "Só contratos ativos recebem pagamento de parcela. Ative o contrato primeiro."));
        assertThat(jdbc.queryForObject("SELECT parcelas_pagas FROM financiamentos WHERE id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void patchStatus_comParcelaPaga_naoVoltaParaAnaliseNemAprovado() throws Exception {
        long id = criarNivus("ativo");
        mockMvc.perform(patch("/api/financiamentos/{id}/parcela", id)).andExpect(status().isOk());

        mudarStatus(id, "em_analise")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Contrato com parcela paga não volta para em análise nem para aprovado."));
        mudarStatus(id, "aprovado").andExpect(status().isConflict());
        mudarStatus(id, "cancelado").andExpect(status().isOk());
    }

    @Test
    void patchStatus_semParcelaPaga_podeVoltarParaAnalise() throws Exception {
        long id = criarNivus("ativo");

        mudarStatus(id, "em_analise")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("em_analise"));
    }

    // O contrato que pagou uma venda nao e cancelado: a venda ficaria "financiada" por nada.
    @Test
    void patchStatus_cancelarContratoQuePagouUmaVenda_409() throws Exception {
        long id = criarNivus("ativo");
        jdbc.update("""
                INSERT INTO vendas (veiculo_id, cliente_id, vendedor_id, valor_venda, data_venda, forma_pagamento, financiamento_id)
                VALUES (?, ?, (SELECT id FROM funcionarios LIMIT 1), 109500.00, CURRENT_DATE, 'financiamento', ?)""",
                nivus, cliente, id);

        mudarStatus(id, "cancelado")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este contrato pagou uma venda e não pode ser cancelado."));
        assertThat(jdbc.queryForObject("SELECT status FROM financiamentos WHERE id = ?", String.class, id))
                .isEqualTo("ativo");
    }
}
