package br.com.autosystem.consorcio;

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

import java.time.LocalDate;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/consorcios (card C4): grupos, cadastro com plano do grupo, regras da tela,
// edição e exclusão. Filtro de segurança desligado (escopo/perfis no *EscopoContratoTest).
@AutoConfigureMockMvc(addFilters = false)
class ConsorcioContratoTest extends IntegracaoTest {

    // A adesao nao pode ser anterior a hoje no cadastro: as datas dos testes partem do "hoje" do Clock.
    private static final String HOJE = LocalDate.now(Fuso.PADRAO).toString();
    private static final String DEPOIS = LocalDate.now(Fuso.PADRAO).plusDays(7).toString();

    @Autowired
    MockMvc mockMvc;

    private Long cliente;
    private Long beatriz;

    @BeforeEach
    void seed() {
        beatriz = vendedorAtivo("Beatriz Ramos");
        administradoraNosGrupos();
        cliente = jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Letícia Barbosa Faria', '98765432100', '21987710034') RETURNING id",
                Long.class);
    }

    private static String q(String s) {
        return s == null ? "null" : "\"" + s + "\"";
    }

    private String corpo(String vendedor, String grupo, String carta, int parcelas, String adesao,
                         String status, String tipoLance, String lance) {
        return """
                {"cliente_id":%d,"vendedor":%s,"grupo":%s,"valor_carta":%s,
                 "parcelas":%d,"data_adesao":"%s","status":%s,"tipo_lance":%s,"valor_lance":%s}
                """.formatted(cliente, q(vendedor), q(grupo), carta, parcelas, adesao, q(status), q(tipoLance),
                lance == null ? "null" : lance);
    }

    private String padrao(String status) {
        return corpo("Beatriz Ramos", "GRP-2026-02", "120000.00", 80, HOJE, status, "sem_lance", null);
    }

    private ResultActions criar(String corpo) throws Exception {
        return mockMvc.perform(post("/api/consorcios").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions atualizar(long id, String corpo) throws Exception {
        return mockMvc.perform(put("/api/consorcios/{id}", id).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long idDe(ResultActions resposta) throws Exception {
        return ((Number) JsonPath.read(resposta.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    @Test
    void grupos_listaOsCincoDoFront_doMenorParaOMaiorLimite() throws Exception {
        mockMvc.perform(get("/api/consorcios/grupos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].codigo").value("GRP-2026-01"))
                .andExpect(jsonPath("$[0].limite_carta").value(80000.00))
                .andExpect(jsonPath("$[0].taxa_administracao").value(16.00))
                .andExpect(jsonPath("$[4].codigo").value("GRP-2026-05"));
    }

    @Test
    void post_criaCota_comTaxasDoGrupo_planoCalculado_eNumeroDeCincoDigitos() throws Exception {
        criar(padrao(null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero_cota").value(allOf(greaterThanOrEqualTo(10000), lessThanOrEqualTo(99999))))
                .andExpect(jsonPath("$.grupo").value("GRP-2026-02"))
                .andExpect(jsonPath("$.taxa_administracao").value(17.00))
                .andExpect(jsonPath("$.fundo_reserva").value(2.00))
                .andExpect(jsonPath("$.valor_total_plano").value(142800.00))
                .andExpect(jsonPath("$.valor_parcela").value(1785.00))
                .andExpect(jsonPath("$.status").value("em_analise"))    // ausente -> em análise
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"))
                .andExpect(jsonPath("$.valor_lance").value(nullValue()))
                .andExpect(jsonPath("$.veiculo_id").value(nullValue()))
                .andExpect(jsonPath("$.cliente.nome").value("Letícia Barbosa Faria"));
    }

    @Test
    void post_semLance_descartaValorDoLance() throws Exception {
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "120000.00", 80, HOJE, "aguardando_primeira_parcela", "sem_lance", "5000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(nullValue()));
    }

    @Test
    void post_regrasDaTela_respondem422NoCampo() throws Exception {
        criar(corpo("Beatriz Ramos", "GRP-2026-01", "90000.00", 80, HOJE, null, "sem_lance", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_carta").value("O valor da carta ultrapassa o limite deste grupo."));
        criar(corpo("Beatriz Ramos", "GRP-XXXX", "90000.00", 80, HOJE, null, "sem_lance", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.grupo").value("Selecione um grupo de consórcio."));
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "100000.00", 50, HOJE, null, "sem_lance", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.parcelas").value("Selecione uma quantidade de parcelas válida."));
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "100000.00", 80, HOJE, null, "livre", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance").value("Informe o valor do lance."));
        criar(corpo(null, "GRP-2026-02", "100000.00", 80, HOJE, null, "sem_lance", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("Selecione um vendedor."));
        criar(padrao("cancelado"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status").exists());
    }

    @Test
    void post_clienteInexistente_retorna404() throws Exception {
        criar(padrao(null).replace("\"cliente_id\":" + cliente, "\"cliente_id\":9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Cliente não encontrado."));
    }

    @Test
    void put_recalculaPlanoPeloNovoGrupo_eMantemONumeroDaCota() throws Exception {
        ResultActions criada = criar(padrao("aguardando_primeira_parcela")).andExpect(status().isCreated());
        long id = idDe(criada);
        int numero = JsonPath.read(criada.andReturn().getResponse().getContentAsString(), "$.numero_cota");

        atualizar(id, corpo("Beatriz Ramos", "GRP-2026-03", "150000.00", 100, HOJE, "em_analise", "livre", "30000.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero_cota").value(numero))
                .andExpect(jsonPath("$.taxa_administracao").value(18.00))
                .andExpect(jsonPath("$.valor_total_plano").value(180000.00))
                .andExpect(jsonPath("$.valor_parcela").value(1800.00))
                .andExpect(jsonPath("$.status").value("em_analise"))
                .andExpect(jsonPath("$.valor_lance").value(30000.00));
    }

    @Test
    void put_mesmoVendedorJaDesligado_continuaEditavel() throws Exception {
        long id = idDe(criar(padrao("aguardando_primeira_parcela")).andExpect(status().isCreated()));
        jdbc.update("UPDATE funcionarios SET status = 'inativo' WHERE id = ?", beatriz);

        atualizar(id, padrao("aguardando_primeira_parcela")).andExpect(status().isOk())
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"));
    }

    @Test
    void put_encerradaNaoAltera_eEncerradoNaoSeEscolhe() throws Exception {
        long id = idDe(criar(padrao("aguardando_primeira_parcela")).andExpect(status().isCreated()));

        atualizar(id, padrao("encerrado"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status").exists());

        atualizar(id, padrao("cancelado")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelado"));

        jdbc.update("UPDATE consorcios SET status = 'encerrado' WHERE id = ?", id);
        atualizar(id, padrao("aguardando_primeira_parcela"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Consórcios encerrados não podem ser alterados."));
    }

    @Test
    void delete_emAnalise_204_contemplada_409_inexistente_404() throws Exception {
        long emAnalise = idDe(criar(padrao(null)).andExpect(status().isCreated()));
        long contemplada = idDe(criar(padrao(null)).andExpect(status().isCreated()));
        jdbc.update("UPDATE consorcios SET status = 'contemplado' WHERE id = ?", contemplada);

        mockMvc.perform(delete("/api/consorcios/{id}", emAnalise)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/consorcios/{id}", contemplada))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Consórcios com a 1ª parcela confirmada não podem ser excluídos."));
        mockMvc.perform(delete("/api/consorcios/{id}", 9999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Consórcio não encontrado."));
    }

    @Test
    void put_inexistente_404() throws Exception {
        atualizar(9999, padrao("aguardando_primeira_parcela"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Consórcio não encontrado."));
    }

    @Test
    void get_ordenaPorAdesaoDecrescente() throws Exception {
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "100000.00", 80, HOJE, null, "sem_lance", null));
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "110000.00", 80, DEPOIS, null, "sem_lance", null));

        mockMvc.perform(get("/api/consorcios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].data_adesao").value(DEPOIS))
                .andExpect(jsonPath("$[1].data_adesao").value(HOJE));
    }

    // ---- lance fixo e lance embutido ----

    private String comLance(String carta, String tipoLance, String lance) {
        return corpo("Beatriz Ramos", "GRP-2026-02", carta, 80, HOJE, "aguardando_primeira_parcela", tipoLance, lance);
    }

    @Test
    void grupos_trazemOLanceFixoEOTetoDoEmbutido() throws Exception {
        mockMvc.perform(get("/api/consorcios/grupos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lance_fixo_percentual").value(25.00))
                .andExpect(jsonPath("$[0].lance_embutido_maximo").value(30.00))
                .andExpect(jsonPath("$[4].lance_fixo_percentual").value(25.00))
                .andExpect(jsonPath("$[4].lance_embutido_maximo").value(30.00));
    }

    // O lance fixo e do grupo (25% da carta): o valor que vier no corpo nao conta.
    @Test
    void post_lanceFixo_valorCalculadoPeloGrupo_ignoraOQueVeioNoCorpo() throws Exception {
        criar(comLance("120000.00", "fixo", "1.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo_lance").value("fixo"))
                .andExpect(jsonPath("$.valor_lance").value(30000.00))
                .andExpect(jsonPath("$.credito_liquido").value(120000.00));
    }

    @Test
    void post_lanceFixo_semValorNoCorpo_201() throws Exception {
        criar(comLance("100000.00", "fixo", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(25000.00));
    }

    // O lance embutido sai da propria carta: o credito que sobra para a compra diminui.
    @Test
    void post_lanceEmbutido_dentroDoTeto_201_eReduzOCreditoLiquido() throws Exception {
        criar(comLance("120000.00", "embutido", "30000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo_lance").value("embutido"))
                .andExpect(jsonPath("$.valor_lance").value(30000.00))
                .andExpect(jsonPath("$.credito_liquido").value(90000.00))
                // Total e parcela do plano continuam sobre a carta cheia.
                .andExpect(jsonPath("$.valor_total_plano").value(142800.00))
                .andExpect(jsonPath("$.valor_parcela").value(1785.00));
    }

    @Test
    void post_lanceEmbutido_exatamenteNoTeto_201() throws Exception {
        criar(comLance("120000.00", "embutido", "36000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.credito_liquido").value(84000.00));
    }

    @Test
    void post_lanceEmbutido_acimaDoTeto_422ComOLimiteNaMensagem() throws Exception {
        criar(comLance("120000.00", "embutido", "36000.01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance")
                        .value("O lance embutido deste grupo é de no máximo 30,00% da carta (R$ 36.000,00)."));
    }

    @Test
    void post_lanceEmbutido_semValor_422() throws Exception {
        criar(comLance("120000.00", "embutido", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance").value("Informe o valor do lance."));
        criar(comLance("120000.00", "embutido", "0"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance").value("Informe o valor do lance."));
    }

    // Lance livre e pago com recursos proprios: nao tem teto do grupo e nao mexe no credito.
    @Test
    void post_lanceLivre_naoTemTetoDoGrupo_eNaoReduzOCredito() throws Exception {
        criar(comLance("120000.00", "livre", "50000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(50000.00))
                .andExpect(jsonPath("$.credito_liquido").value(120000.00));
    }

    @Test
    void post_semLance_creditoLiquidoEACartaInteira() throws Exception {
        criar(padrao("aguardando_primeira_parcela"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.credito_liquido").value(120000.00));
    }

    @Test
    void post_tipoDeLanceForaDaLista_422ComOsValoresAceitos() throws Exception {
        criar(comLance("120000.00", "parcelado", "1000.00"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.tipo_lance")
                        .value("Valor inválido. Valores aceitos: sem_lance, livre, fixo, embutido."));
    }

    // O PUT recalcula como o POST: mudou a carta, muda o lance fixo; e o embutido e conferido de novo.
    @Test
    void put_recalculaOLanceFixoPelaNovaCarta() throws Exception {
        long id = idDe(criar(comLance("120000.00", "livre", "10000.00")));

        atualizar(id, comLance("100000.00", "fixo", "10000.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo_lance").value("fixo"))
                .andExpect(jsonPath("$.valor_lance").value(25000.00));
    }

    @Test
    void put_cartaMenorDeixaOEmbutidoAcimaDoTeto_422() throws Exception {
        long id = idDe(criar(comLance("120000.00", "embutido", "36000.00")));

        atualizar(id, comLance("100000.00", "embutido", "36000.00"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance")
                        .value("O lance embutido deste grupo é de no máximo 30,00% da carta (R$ 30.000,00)."));
    }

    @Test
    void put_trocaEmbutidoPorSemLance_devolveOCreditoInteiro() throws Exception {
        long id = idDe(criar(comLance("120000.00", "embutido", "30000.00")));

        atualizar(id, comLance("120000.00", "sem_lance", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valor_lance").value(nullValue()))
                .andExpect(jsonPath("$.credito_liquido").value(120000.00));
    }

    // ---- lance fixo informado em percentual e lance livre limitado a carta ----

    @Test
    void cartaMinimaValeNaCriacao_eNaAlteracaoEfetiva_semRetroagir() throws Exception {
        criar(comPercentual("9999.99", "25")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_carta").exists());
        long id = idDe(criar(comPercentual("10000.00", "25")).andExpect(status().isCreated()));
        // Simula registro histórico exclusivamente no PostgreSQL descartável do Testcontainers.
        jdbc.update("UPDATE consorcios SET valor_carta=8000, valor_lance=2000 WHERE id=?", id);
        atualizar(id, comPercentual("8000.00", "25")).andExpect(status().isOk())
                .andExpect(jsonPath("$.valor_carta").value(8000));
        atualizar(id, comPercentual("9000.00", "25")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_carta").exists());
        atualizar(id, comPercentual("10000.00", "25")).andExpect(status().isOk());
    }

    @Test
    void percentualOriginalPersiste_emEdicaoStatusCancelamentoEConsulta() throws Exception {
        for (String percentual : new String[]{"22.50", "25.00"}) {
            long id = idDe(criar(comPercentual("100000.01", percentual)).andExpect(status().isCreated()));
            for (String situacao : new String[]{"aguardando_primeira_parcela", "em_analise", "cancelado"}) {
                atualizar(id, comPercentual("100000.01", percentual).replace("\"aguardando_primeira_parcela\"", "\"" + situacao + "\""))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.percentual_lance").value(Double.parseDouble(percentual)));
                mockMvc.perform(get("/api/consorcios")).andExpect(status().isOk())
                        .andExpect(jsonPath("$[?(@.id == " + id + ")].percentual_lance",
                                org.hamcrest.Matchers.contains(Double.parseDouble(percentual))));
            }
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                    "SELECT percentual_lance FROM consorcios WHERE id=?", java.math.BigDecimal.class, id))
                    .isEqualByComparingTo(percentual);
        }
        criar(comPercentual("10000", "22.555")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.percentual_lance").exists());
    }

    @Test
    void historicoSemPercentual_naoInventaOriginalNemRecalculaLance() throws Exception {
        long id = idDe(criar(comPercentual("10000", "25")));
        jdbc.update("UPDATE consorcios SET percentual_lance=NULL, valor_carta=8000, valor_lance=1999.99 WHERE id=?", id);
        mockMvc.perform(get("/api/consorcios")).andExpect(jsonPath("$[0].percentual_lance").value(nullValue()));
        for (String situacao : new String[]{"aguardando_primeira_parcela", "em_analise", "cancelado"}) {
            atualizar(id, comPercentual("8000", "null").replace("\"aguardando_primeira_parcela\"", "\"" + situacao + "\""))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.valor_lance").value(1999.99))
                    .andExpect(jsonPath("$.percentual_lance").value(nullValue()));
        }
        atualizar(id, comPercentual("10000", "null")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.percentual_lance").exists());
        atualizar(id, comPercentual("8000", "null").replace("GRP-2026-02", "GRP-2026-01"))
                .andExpect(status().isUnprocessableEntity());
        atualizar(id, comPercentual("8000", "null").replace("\"valor_lance\":null", "\"valor_lance\":2000"))
                .andExpect(status().isUnprocessableEntity());
        atualizar(id, comPercentual("10000", "25")).andExpect(status().isOk())
                .andExpect(jsonPath("$.valor_lance").value(2500))
                .andExpect(jsonPath("$.percentual_lance").value(25));
    }

    @Test
    void percentualPersistidoNaoDependeDaDivisaoDoLance_eAusenciaNoPutNaoUsaPadrao() throws Exception {
        long id = idDe(criar(comPercentual("10000", "22.50")));
        // Representação histórica extrema: a resposta deve ler a coluna, não dividir 0,01 / 0,02.
        jdbc.update("UPDATE consorcios SET valor_carta=0.02, valor_lance=0.01 WHERE id=?", id);
        mockMvc.perform(get("/api/consorcios")).andExpect(jsonPath("$[0].percentual_lance").value(22.5));
        jdbc.update("UPDATE consorcios SET valor_carta=10000, valor_lance=2250 WHERE id=?", id);
        atualizar(id, comPercentual("10000", "null")).andExpect(status().isOk())
                .andExpect(jsonPath("$.percentual_lance").value(22.5)).andExpect(jsonPath("$.valor_lance").value(2250));
        atualizar(id, comLance("10000", "livre", "1000")).andExpect(status().isOk())
                .andExpect(jsonPath("$.percentual_lance").value(nullValue()));
    }

    @Test
    void statusECancelamentoPreservamTaxasPlanoEParcelaHistoricos() throws Exception {
        long id = idDe(criar(comPercentual("10000", "25")));
        jdbc.update("""
                UPDATE consorcios SET valor_carta=8000, percentual_lance=NULL, valor_lance=1999.99,
                taxa_administracao=10, fundo_reserva=1, seguro=0, valor_total_plano=8880, valor_parcela=111
                WHERE id=?""", id);
        for (String situacao : new String[]{"em_analise", "cancelado", "aguardando_primeira_parcela"}) {
            atualizar(id, comPercentual("8000", "null").replace("\"aguardando_primeira_parcela\"", "\"" + situacao + "\""))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.taxa_administracao").value(10))
                    .andExpect(jsonPath("$.fundo_reserva").value(1))
                    .andExpect(jsonPath("$.valor_total_plano").value(8880))
                    .andExpect(jsonPath("$.valor_parcela").value(111))
                    .andExpect(jsonPath("$.valor_lance").value(1999.99))
                    .andExpect(jsonPath("$.percentual_lance").value(nullValue()));
        }
        atualizar(id, comPercentual("10000", "25")).andExpect(status().isOk())
                .andExpect(jsonPath("$.taxa_administracao").value(17))
                .andExpect(jsonPath("$.valor_total_plano").value(11900));
    }

    private String comPercentual(String carta, String percentual) {
        return """
                {"cliente_id":%d,"vendedor":"Beatriz Ramos",
                 "grupo":"GRP-2026-02","valor_carta":%s,"parcelas":80,"data_adesao":"%s","status":"aguardando_primeira_parcela",
                 "tipo_lance":"fixo","valor_lance":null,"percentual_lance":%s}
                """.formatted(cliente, carta, HOJE, percentual);
    }

    @Test
    void post_lanceFixoComPercentualNaFaixa_calculaOValorEDevolveOPercentual() throws Exception {
        criar(comPercentual("120000.00", "22.50"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo_lance").value("fixo"))
                .andExpect(jsonPath("$.valor_lance").value(27000.00))
                .andExpect(jsonPath("$.percentual_lance").value(22.50))
                .andExpect(jsonPath("$.credito_liquido").value(120000.00));
    }

    @Test
    void post_lanceFixoComPercentualNosExtremosDaFaixa_201() throws Exception {
        criar(comPercentual("100000.00", "20.00")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(20000.00));
        criar(comPercentual("100000.00", "30.00")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(30000.00));
    }

    @Test
    void post_lanceFixoComPercentualForaDaFaixa_422NoCampoPercentualLance() throws Exception {
        criar(comPercentual("100000.00", "19.99"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.percentual_lance")
                        .value("O lance fixo deve ficar entre 20,00% e 30,00% da carta."));
        criar(comPercentual("100000.00", "30.01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.percentual_lance").exists());
    }

    @Test
    void post_lanceFixoSemPercentual_usaOPercentualDoGrupo_eDevolveOPercentual() throws Exception {
        criar(comLance("100000.00", "fixo", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(25000.00))
                .andExpect(jsonPath("$.percentual_lance").value(25.00));
    }

    @Test
    void percentualLance_soValeParaLanceFixo_naoApareceNosDemaisTipos() throws Exception {
        criar(comLance("120000.00", "livre", "10000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.percentual_lance").value(nullValue()));
        criar(padrao("aguardando_primeira_parcela"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.percentual_lance").value(nullValue()));
    }

    @Test
    void put_trocaOPercentualDoLanceFixo_recalculaOValor() throws Exception {
        long id = idDe(criar(comPercentual("100000.00", "20.00")));

        atualizar(id, comPercentual("100000.00", "28.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valor_lance").value(28000.00))
                .andExpect(jsonPath("$.percentual_lance").value(28.00));
    }

    @Test
    void post_lanceLivreAteOValorDaCarta_201() throws Exception {
        criar(comLance("100000.00", "livre", "100000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(100000.00))
                .andExpect(jsonPath("$.credito_liquido").value(100000.00));
    }

    @Test
    void post_lanceLivreMaiorQueACarta_422NoCampoValorLance() throws Exception {
        criar(comLance("100000.00", "livre", "100000.01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance")
                        .value("O lance livre não pode ser maior que o valor da carta (R$ 100.000,00)."));
    }

    @Test
    void put_cartaMenorDeixaOLanceLivreAcimaDaCarta_422() throws Exception {
        long id = idDe(criar(comLance("120000.00", "livre", "110000.00")));

        atualizar(id, comLance("100000.00", "livre", "110000.00"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance").exists());
    }
}
