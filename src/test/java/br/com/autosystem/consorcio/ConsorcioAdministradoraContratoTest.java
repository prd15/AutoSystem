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

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Card das instituicoes parceiras: o grupo de consorcio pertence a uma administradora parceira e a cota
// guarda a administradora com que foi feita. Quem pode vincular (so admin) esta na matriz de acesso.
@AutoConfigureMockMvc(addFilters = false)
class ConsorcioAdministradoraContratoTest extends IntegracaoTest {

    private static final String HOJE = LocalDate.now(br.com.autosystem.commons.Fuso.PADRAO).toString();

    @Autowired
    MockMvc mockMvc;

    private Long cliente;
    private Long aurora;

    @BeforeEach
    void seed() {
        vendedorAtivo("Beatriz Ramos");
        cliente = jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone) VALUES ('Letícia Barbosa Faria', '98765432100', '21987710034')
                RETURNING id""", Long.class);
        aurora = parceiro("Consórcio Aurora", "administradora", true);
    }

    @Test
    void vincularAdministradora_aoGrupo_eAListaDeGruposMostra() throws Exception {
        vincular("GRP-2026-02", aurora)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("GRP-2026-02"))
                .andExpect(jsonPath("$.administradora_id").value(aurora))
                .andExpect(jsonPath("$.administradora").value("Consórcio Aurora"))
                .andExpect(jsonPath("$.administradora_ativa").value(true));

        mockMvc.perform(get("/api/consorcios/grupos"))
                .andExpect(jsonPath("$[1].administradora").value("Consórcio Aurora"))
                .andExpect(jsonPath("$[0].administradora_id").doesNotExist());
    }

    @Test
    void vincularAdministradora_inativaBancoOuAusente_422_eGrupoInexistente_404() throws Exception {
        Long inativa = parceiro("Consórcio Antigo", "administradora", false);
        Long banco = parceiro("Banco Horizonte", "banco", true);

        vincular("GRP-2026-02", inativa)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.administradora_id")
                        .value("A administradora Consórcio Antigo está inativa e não pode ser usada em cotas novas."));
        vincular("GRP-2026-02", banco)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.administradora_id").value("Selecione uma administradora parceira cadastrada."));
        mockMvc.perform(put("/api/consorcios/grupos/{codigo}/administradora", "GRP-2026-02")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.administradora_id").value("Selecione a administradora parceira."));
        vincular("GRP-9999", aurora)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Grupo de consórcio não encontrado."));
    }

    @Test
    void cota_saiComAAdministradoraDoGrupo() throws Exception {
        vincular("GRP-2026-02", aurora).andExpect(status().isOk());

        criar("GRP-2026-02")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.administradora_id").value(aurora))
                .andExpect(jsonPath("$.administradora").value("Consórcio Aurora"));
    }

    @Test
    void cota_emGrupoSemAdministradora_422() throws Exception {
        criar("GRP-2026-02")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.grupo")
                        .value("Este grupo ainda não tem administradora parceira. Peça ao administrador para vincular uma."));
    }

    // Administradora inativa nao entra em cota nova; a cota que ja existe segue editavel no mesmo grupo.
    @Test
    void cota_comAdministradoraInativa_422NaNova_masAExistenteContinuaEditavel() throws Exception {
        vincular("GRP-2026-02", aurora).andExpect(status().isOk());
        long existente = idDe(criar("GRP-2026-02").andExpect(status().isCreated()));
        jdbc.update("UPDATE parceiros SET ativo = FALSE WHERE id = ?", aurora);

        criar("GRP-2026-02")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.grupo")
                        .value("A administradora Consórcio Aurora está inativa e não pode ser usada em cotas novas."));
        mockMvc.perform(put("/api/consorcios/{id}", existente).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("GRP-2026-02").replace("120000.00", "110000.00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.administradora").value("Consórcio Aurora"));
    }

    // Trocar de grupo leva a cota para a administradora do grupo novo (que precisa estar ativa).
    @Test
    void cota_queMudaDeGrupo_passaParaAAdministradoraDoGrupoNovo() throws Exception {
        Long rota = parceiro("Rota Consórcios", "administradora", true);
        vincular("GRP-2026-02", aurora).andExpect(status().isOk());
        vincular("GRP-2026-03", rota).andExpect(status().isOk());
        long id = idDe(criar("GRP-2026-02").andExpect(status().isCreated()));

        mockMvc.perform(put("/api/consorcios/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("GRP-2026-03")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grupo").value("GRP-2026-03"))
                .andExpect(jsonPath("$.administradora").value("Rota Consórcios"));
    }

    // ---- apoio ----

    private ResultActions vincular(String grupo, Long administradora) throws Exception {
        return mockMvc.perform(put("/api/consorcios/grupos/{codigo}/administradora", grupo)
                .contentType(MediaType.APPLICATION_JSON).content("{\"administradora_id\":" + administradora + "}"));
    }

    private ResultActions criar(String grupo) throws Exception {
        return mockMvc.perform(post("/api/consorcios").contentType(MediaType.APPLICATION_JSON).content(corpo(grupo)));
    }

    private String corpo(String grupo) {
        return """
                {"cliente_id":%d,"vendedor":"Beatriz Ramos","grupo":"%s","valor_carta":120000.00,
                 "parcelas":80,"data_adesao":"%s","tipo_lance":"sem_lance"}""".formatted(cliente, grupo, HOJE);
    }

    private long idDe(ResultActions resposta) throws Exception {
        return ((Number) JsonPath.read(resposta.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private Long parceiro(String nome, String tipo, boolean ativo) {
        return jdbc.queryForObject("INSERT INTO parceiros (nome, tipo, ativo) VALUES (?, ?, ?) RETURNING id",
                Long.class, nome, tipo, ativo);
    }
}
