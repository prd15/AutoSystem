package br.com.autosystem.consorcio;

import br.com.autosystem.IntegracaoTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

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

    @Autowired
    MockMvc mockMvc;

    private Long cliente;
    private Long beatriz;

    @BeforeEach
    void seed() {
        beatriz = vendedorAtivo("Beatriz Ramos");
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
                {"cliente_id":%d,"vendedor":%s,"administradora":"AutoSystem Consórcios","grupo":%s,"valor_carta":%s,
                 "parcelas":%d,"data_adesao":"%s","status":%s,"tipo_lance":%s,"valor_lance":%s}
                """.formatted(cliente, q(vendedor), q(grupo), carta, parcelas, adesao, q(status), q(tipoLance),
                lance == null ? "null" : lance);
    }

    private String padrao(String status) {
        return corpo("Beatriz Ramos", "GRP-2026-02", "120000.00", 80, "2026-09-05", status, "sem_lance", null);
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
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "120000.00", 80, "2026-09-05", "ativo", "sem_lance", "5000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(nullValue()));
    }

    @Test
    void post_regrasDaTela_respondem422NoCampo() throws Exception {
        criar(corpo("Beatriz Ramos", "GRP-2026-01", "90000.00", 80, "2026-09-05", null, "sem_lance", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_carta").value("O valor da carta ultrapassa o limite deste grupo."));
        criar(corpo("Beatriz Ramos", "GRP-XXXX", "90000.00", 80, "2026-09-05", null, "sem_lance", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.grupo").value("Selecione um grupo de consórcio."));
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "100000.00", 50, "2026-09-05", null, "sem_lance", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.parcelas").value("Selecione uma quantidade de parcelas válida."));
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "100000.00", 80, "2026-09-05", null, "livre", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance").value("Informe o valor do lance."));
        criar(corpo(null, "GRP-2026-02", "100000.00", 80, "2026-09-05", null, "sem_lance", null))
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
        ResultActions criada = criar(padrao("ativo")).andExpect(status().isCreated());
        long id = idDe(criada);
        int numero = JsonPath.read(criada.andReturn().getResponse().getContentAsString(), "$.numero_cota");

        atualizar(id, corpo("Beatriz Ramos", "GRP-2026-03", "150000.00", 100, "2026-09-05", "contemplado", "livre", "30000.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero_cota").value(numero))
                .andExpect(jsonPath("$.taxa_administracao").value(18.00))
                .andExpect(jsonPath("$.valor_total_plano").value(180000.00))
                .andExpect(jsonPath("$.valor_parcela").value(1800.00))
                .andExpect(jsonPath("$.status").value("contemplado"))
                .andExpect(jsonPath("$.valor_lance").value(30000.00));
    }

    @Test
    void put_mesmoVendedorJaDesligado_continuaEditavel() throws Exception {
        long id = idDe(criar(padrao("ativo")).andExpect(status().isCreated()));
        jdbc.update("UPDATE funcionarios SET status = 'inativo' WHERE id = ?", beatriz);

        atualizar(id, padrao("ativo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.vendedor").value("Beatriz Ramos"));
    }

    @Test
    void put_encerradaNaoAltera_eEncerradoNaoSeEscolhe() throws Exception {
        long id = idDe(criar(padrao("ativo")).andExpect(status().isCreated()));

        atualizar(id, padrao("encerrado"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status").exists());

        atualizar(id, padrao("cancelado")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelado"));

        jdbc.update("UPDATE consorcios SET status = 'encerrado' WHERE id = ?", id);
        atualizar(id, padrao("ativo"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Consórcios encerrados não podem ser alterados."));
    }

    @Test
    void delete_emAnalise_204_contemplada_409_inexistente_404() throws Exception {
        long emAnalise = idDe(criar(padrao(null)).andExpect(status().isCreated()));
        long contemplada = idDe(criar(corpo("Beatriz Ramos", "GRP-2026-02", "100000.00", 80, "2026-09-05",
                "contemplado", "sem_lance", null)).andExpect(status().isCreated()));

        mockMvc.perform(delete("/api/consorcios/{id}", emAnalise)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/consorcios/{id}", contemplada))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Consórcios contemplados ou encerrados não podem ser excluídos."));
        mockMvc.perform(delete("/api/consorcios/{id}", 9999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Consórcio não encontrado."));
    }

    @Test
    void get_ordenaPorAdesaoDecrescente() throws Exception {
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "100000.00", 80, "2026-08-01", null, "sem_lance", null));
        criar(corpo("Beatriz Ramos", "GRP-2026-02", "110000.00", 80, "2026-09-10", null, "sem_lance", null));

        mockMvc.perform(get("/api/consorcios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].data_adesao").value("2026-09-10"))
                .andExpect(jsonPath("$[1].data_adesao").value("2026-08-01"));
    }
}
