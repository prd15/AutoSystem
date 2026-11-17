package br.com.autosystem.configuracao;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/configuracoes: GET traz os defaults agrupados; PUT atualiza; PUT invalido -> 422.
// configuracoes nao e truncada pelo IntegracaoTest, entao reseto para os defaults a cada teste.
@AutoConfigureMockMvc(addFilters = false)
class ConfiguracaoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ConfiguracaoRepository repository;

    @BeforeEach
    void resetConfig() {
        Configuracao c = repository.findTopByOrderByIdAsc().orElseThrow();
        c.setNome("Concessionária Central");
        c.setCnpj(null);
        c.setTelefone(null);
        c.setEmail(null);
        c.setCidade(null);
        c.setUf(null);
        c.setComissaoPadrao(new BigDecimal("1.50"));
        c.setLimiteDesconto(new BigDecimal("10.00"));
        c.setDiaPagamentoComissao(31);
        c.setPrazoPrimeiraParcela(30);
        c.setPrazoReservaDias(7);
        c.setDescontoPrimeiraParcelaFinanciamento(new BigDecimal("5.00"));
        c.setDescontoPrimeiraParcelaConsorcio(new BigDecimal("5.00"));
        repository.save(c);
    }

    @Test
    void get_retornaDefaultsAgrupados() throws Exception {
        mockMvc.perform(get("/api/configuracoes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.concessionaria.nome").value("Concessionária Central"))
                .andExpect(jsonPath("$.comercial.comissao_padrao").isNumber())
                .andExpect(jsonPath("$.comercial.limite_desconto").isNumber())
                .andExpect(jsonPath("$.financeiro.dia_pagamento_comissao").value(31))
                .andExpect(jsonPath("$.financeiro.prazo_primeira_parcela").value(30))
                .andExpect(jsonPath("$.comercial.prazo_reserva_dias").value(7))
                .andExpect(jsonPath("$.financeiro.desconto_primeira_parcela").value(5.00))
                .andExpect(jsonPath("$.consorcio.desconto_primeira_parcela").value(5.00));
    }

    @Test
    void put_atualiza_eDevolveOSalvo() throws Exception {
        String corpo = """
                {"concessionaria":{"nome":"Auto Novo","cnpj":null,"telefone":null,"email":null,"cidade":"Uberlandia","uf":"mg"},
                 "comercial":{"comissao_padrao":2.00,"limite_desconto":8.00},
                 "financeiro":{"dia_pagamento_comissao":15,"prazo_primeira_parcela":45}}""";

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.concessionaria.nome").value("Auto Novo"))
                .andExpect(jsonPath("$.concessionaria.uf").value("MG"))
                .andExpect(jsonPath("$.financeiro.dia_pagamento_comissao").value(15));

        mockMvc.perform(get("/api/configuracoes"))
                .andExpect(jsonPath("$.concessionaria.nome").value("Auto Novo"))
                .andExpect(jsonPath("$.financeiro.prazo_primeira_parcela").value(45));
    }

    // Teto do teto: a decisao do P.O. de 18/09/2026 limita o desconto a 10%, e a API recusa
    // configurar acima disso - antes aceitava ate 100%, e a venda continuava barrando em 10%.
    @Test
    void put_comLimiteDescontoAcimaDeDez_retorna422() throws Exception {
        String corpo = """
                {"concessionaria":{"nome":"Auto X"},
                 "comercial":{"comissao_padrao":1.50,"limite_desconto":15.00},
                 "financeiro":{"dia_pagamento_comissao":30,"prazo_primeira_parcela":30}}""";

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['comercial.limite_desconto']")
                        .value("O limite de desconto não pode passar de 10%"));
    }

    @Test
    void put_comComissaoInvalida_retorna422() throws Exception {
        String corpo = """
                {"concessionaria":{"nome":"Auto X"},
                 "comercial":{"comissao_padrao":150.00,"limite_desconto":10.00},
                 "financeiro":{"dia_pagamento_comissao":30,"prazo_primeira_parcela":30}}""";

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void prazoPrimeiraParcela_minimoUmDia_rejeitaZeroESalvaUm() throws Exception {
        String corpo = """
                {"concessionaria":{"nome":"Auto QA"},
                 "comercial":{"comissao_padrao":1.50,"limite_desconto":10.00},
                 "financeiro":{"dia_pagamento_comissao":30,"prazo_primeira_parcela":%d}}""";
        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(corpo.formatted(0)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financeiro.prazo_primeira_parcela']")
                        .value("O prazo da primeira parcela deve ser de pelo menos 1 dia"));
        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(corpo.formatted(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financeiro.prazo_primeira_parcela").value(1));
    }

    // Decisao do P.O. de 05/11/2026: prazo da reserva de 7 dias, editavel. Opcional no PUT, como os outros
    // limites comerciais: ausente mantem; presente, fica entre 1 e 30 dias.
    @Test
    void prazoDaReserva_putSemOCampoMantem_eComOCampoAltera() throws Exception {
        String corpo = """
                {"concessionaria":{"nome":"Auto QA"},
                 "comercial":{"comissao_padrao":1.50,"limite_desconto":10.00%s},
                 "financeiro":{"dia_pagamento_comissao":30,"prazo_primeira_parcela":30}}""";

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted(",\"prazo_reserva_dias\":31")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['comercial.prazo_reserva_dias']")
                        .value("O prazo da reserva deve ser de no máximo 30 dias"));

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted(",\"prazo_reserva_dias\":10")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comercial.prazo_reserva_dias").value(10));

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(corpo.formatted("")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comercial.prazo_reserva_dias").value(10));
    }

    // Card das instituicoes parceiras: desconto da 1a parcela, um para financiamento e outro para consorcio,
    // de 0 a 10%. Opcional no PUT: ausente mantem.
    @Test
    void descontoDaPrimeiraParcela_putAlteraCadaUm_foraDaFaixaE422_eAusenteMantem() throws Exception {
        String corpo = """
                {"concessionaria":{"nome":"Auto QA"},
                 "comercial":{"comissao_padrao":1.50,"limite_desconto":10.00},
                 "financeiro":{"dia_pagamento_comissao":30,"prazo_primeira_parcela":30%s}%s}""";

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted(",\"desconto_primeira_parcela\":10.5", "")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financeiro.desconto_primeira_parcela']")
                        .value("O desconto da 1ª parcela do financiamento deve ficar entre 0% e 10%"));

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted(",\"desconto_primeira_parcela\":3",
                                ",\"consorcio\":{\"desconto_primeira_parcela\":0}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financeiro.desconto_primeira_parcela").value(3.00))
                .andExpect(jsonPath("$.consorcio.desconto_primeira_parcela").value(0.00));

        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(corpo.formatted("", "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financeiro.desconto_primeira_parcela").value(3.00))
                .andExpect(jsonPath("$.consorcio.desconto_primeira_parcela").value(0.00));
    }
}
