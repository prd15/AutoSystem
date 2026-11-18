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
import java.time.format.DateTimeFormatter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Card das instituicoes parceiras: a loja acompanha a cota so ate a 1a parcela. em_analise ->
// aguardando_primeira_parcela -> ativo (confirmacao) -> contemplado, ou cancelado; depois da confirmacao a
// cota so muda para contemplada (409). Quem confirma (admin e gerente) esta na matriz de acesso.
@AutoConfigureMockMvc(addFilters = false)
class ConsorcioPrimeiraParcelaContratoTest extends IntegracaoTest {

    private static final LocalDate HOJE = LocalDate.now(Fuso.PADRAO);
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired
    MockMvc mockMvc;

    private Long cliente;

    @BeforeEach
    void seed() {
        vendedorAtivo("Beatriz Ramos");
        administradoraNosGrupos();
        cliente = jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone) VALUES ('Letícia Barbosa Faria', '98765432100', '21987710034')
                RETURNING id""", Long.class);
    }

    @Test
    void criar_semVencimento_usaAAdesao_eAceitaSoEmAnaliseOuAguardando() throws Exception {
        criar(corpo("aguardando_primeira_parcela", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("aguardando_primeira_parcela"))
                .andExpect(jsonPath("$.vencimento_primeira_parcela").value(HOJE.toString()))
                .andExpect(jsonPath("$.primeira_parcela_paga_em").doesNotExist());

        for (String situacao : new String[] {"ativo", "contemplado"}) {
            criar(corpo(situacao, null))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.campos.status")
                            .value("A situação inicial deve ser em análise ou aguardando a 1ª parcela."));
        }
    }

    @Test
    void criar_vencimentoAntesDaAdesaoOuAlemDoPrazo_422() throws Exception {
        criar(corpo(null, HOJE.minusDays(1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vencimento_primeira_parcela")
                        .value("O vencimento da 1ª parcela não pode ser anterior à data de adesão."));
        criar(corpo(null, HOJE.plusDays(31)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vencimento_primeira_parcela").value(
                        "O vencimento da 1ª parcela deve ser em até 30 dias depois da adesão (até "
                                + HOJE.plusDays(30).format(BR) + ")."));
        criar(corpo(null, HOJE.plusDays(30)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vencimento_primeira_parcela").value(HOJE.plusDays(30).toString()));
    }

    @Test
    void confirmar_aCotaFicaAtiva_eDepoisSoMudaParaContemplada() throws Exception {
        long id = idDe(criar(corpo("aguardando_primeira_parcela", null)));

        confirmar(id, HOJE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ativo"))
                .andExpect(jsonPath("$.primeira_parcela_paga_em").value(HOJE.toString()));

        confirmar(id, HOJE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("A 1ª parcela desta cota já foi confirmada."));
        for (String situacao : new String[] {"cancelado", "em_analise", "aguardando_primeira_parcela"}) {
            atualizar(id, corpo(situacao, null))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.erro")
                            .value("Depois de confirmada a 1ª parcela, a cota só muda de situação para contemplada."));
        }
        atualizar(id, corpo("contemplado", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("contemplado"));
        atualizar(id, corpo("ativo", null)).andExpect(status().isConflict());
    }

    @Test
    void confirmar_cotaQueNaoAguarda_409_eInexistente_404() throws Exception {
        long emAnalise = idDe(criar(corpo(null, null)));

        confirmar(emAnalise, HOJE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Só cotas aguardando a 1ª parcela podem ter a 1ª parcela confirmada."));
        confirmar(999999L, HOJE)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Consórcio não encontrado."));
    }

    @Test
    void confirmar_dataFuturaAntesDaAdesaoOuAusente_422() throws Exception {
        long id = idDe(criar(corpo("aguardando_primeira_parcela", null)));

        confirmar(id, HOJE.plusDays(1))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_pagamento").value("A data do pagamento não pode ser futura."));
        confirmar(id, HOJE.minusDays(1))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_pagamento")
                        .value("A data do pagamento não pode ser anterior à adesão (" + HOJE.format(BR) + ")."));
        mockMvc.perform(post("/api/consorcios/{id}/primeira-parcela", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_pagamento").value("Informe a data do pagamento da 1ª parcela."));
    }

    // Antes da confirmacao: ativo e contemplado nao se escolhem na edicao; o cancelamento ainda volta atras.
    @Test
    void editar_antesDaPrimeiraParcela_naoEscolheAtivoNemContemplado_eCancelamentoVoltaAtras() throws Exception {
        long id = idDe(criar(corpo("aguardando_primeira_parcela", null)));

        atualizar(id, corpo("ativo", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status").value("A cota fica ativa pela confirmação da 1ª parcela."));
        atualizar(id, corpo("contemplado", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status")
                        .value("Só a cota ativa, com a 1ª parcela confirmada, pode ser contemplada."));
        atualizar(id, corpo("cancelado", null)).andExpect(status().isOk());
        atualizar(id, corpo("aguardando_primeira_parcela", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("aguardando_primeira_parcela"));
    }

    // Sem vencimento no corpo, ele acompanha a adesao: a mesma distancia em dias.
    @Test
    void editar_adesaoSemVencimento_oVencimentoAcompanha() throws Exception {
        long id = idDe(criar(corpo("aguardando_primeira_parcela", HOJE.plusDays(5))));

        atualizar(id, corpo("aguardando_primeira_parcela", null).replace(HOJE.toString(), HOJE.plusDays(2).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data_adesao").value(HOJE.plusDays(2).toString()))
                .andExpect(jsonPath("$.vencimento_primeira_parcela").value(HOJE.plusDays(7).toString()));
    }

    @Test
    void excluir_comAPrimeiraParcelaConfirmada_409() throws Exception {
        long id = idDe(criar(corpo("aguardando_primeira_parcela", null)));
        confirmar(id, HOJE).andExpect(status().isOk());

        mockMvc.perform(delete("/api/consorcios/{id}", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Consórcios com a 1ª parcela confirmada não podem ser excluídos."));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM consorcios", Integer.class)).isEqualTo(1);
    }

    // Desconto da 1a parcela: o % do consorcio nas Configuracoes fica gravado na cota. Paga ate o vencimento,
    // vale o desconto e o subsidio vai para o caixa (1.785,00 × 5% = 89,25).
    @Test
    void confirmar_ateOVencimento_aplicaODescontoGravado_eLancaOSubsidio() throws Exception {
        long id = idDe(criar(corpo("aguardando_primeira_parcela", HOJE.plusDays(5))));
        jdbc.update("UPDATE configuracoes SET desconto_primeira_parcela_consorcio = 2");

        confirmar(id, HOJE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desconto_primeira_parcela").value(5.00))
                .andExpect(jsonPath("$.primeira_parcela_com_desconto").value(1695.75))
                .andExpect(jsonPath("$.primeira_parcela_desconto").value(89.25))
                .andExpect(jsonPath("$.primeira_parcela_valor_pago").value(1695.75));

        var subsidio = jdbc.queryForMap("SELECT * FROM lancamentos");
        assertThat(subsidio).containsEntry("tipo", "saida").containsEntry("categoria", "subsidio")
                .containsEntry("status", "pendente");
        assertThat((java.math.BigDecimal) subsidio.get("valor")).isEqualByComparingTo("89.25");
        assertThat((String) subsidio.get("descricao")).startsWith("Subsídio da 1ª parcela · Consórcio cota ")
                .endsWith(" · Administradora Parceira · Letícia Barbosa Faria");
    }

    @Test
    void confirmar_depoisDoVencimento_semDescontoNemSubsidio() throws Exception {
        long id = idDe(criar(corpo("aguardando_primeira_parcela", null)));
        jdbc.update("UPDATE consorcios SET data_adesao = ?, vencimento_primeira_parcela = ? WHERE id = ?",
                HOJE.minusDays(5), HOJE.minusDays(1), id);

        confirmar(id, HOJE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.primeira_parcela_desconto").value(0.00))
                .andExpect(jsonPath("$.primeira_parcela_valor_pago").value(1785.00));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lancamentos", Integer.class)).isZero();
    }

    // A consulta indica a 1a parcela em atraso e filtra por ela.
    @Test
    void listar_marcaAPrimeiraParcelaEmAtraso_eFiltra() throws Exception {
        long atrasada = idDe(criar(corpo("aguardando_primeira_parcela", null)));
        jdbc.update("UPDATE consorcios SET data_adesao = ?, vencimento_primeira_parcela = ? WHERE id = ?",
                HOJE.minusDays(10), HOJE.minusDays(4), atrasada);
        idDe(criar(corpo("aguardando_primeira_parcela", HOJE.plusDays(3))));

        mockMvc.perform(get("/api/consorcios").param("em_atraso", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(atrasada))
                .andExpect(jsonPath("$[0].em_atraso").value(true))
                .andExpect(jsonPath("$[0].dias_em_atraso").value(4));
        mockMvc.perform(get("/api/consorcios").param("em_atraso", "false"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].dias_em_atraso").value(0));
    }

    // ---- apoio ----

    private String corpo(String status, LocalDate vencimento) {
        return """
                {"cliente_id":%d,"vendedor":"Beatriz Ramos","grupo":"GRP-2026-02","valor_carta":120000.00,
                 "parcelas":80,"data_adesao":"%s","vencimento_primeira_parcela":%s,"status":%s,"tipo_lance":"sem_lance"}"""
                .formatted(cliente, HOJE, vencimento == null ? "null" : "\"" + vencimento + "\"",
                        status == null ? "null" : "\"" + status + "\"");
    }

    private ResultActions criar(String corpo) throws Exception {
        return mockMvc.perform(post("/api/consorcios").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions atualizar(long id, String corpo) throws Exception {
        return mockMvc.perform(put("/api/consorcios/{id}", id).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions confirmar(long id, LocalDate data) throws Exception {
        return mockMvc.perform(post("/api/consorcios/{id}/primeira-parcela", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"data_pagamento\":\"" + data + "\"}"));
    }

    private long idDe(ResultActions resposta) throws Exception {
        String json = resposta.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}
