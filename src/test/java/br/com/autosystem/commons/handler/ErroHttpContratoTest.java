package br.com.autosystem.commons.handler;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de erros HTTP: o back devolve 404/400/405 (nunca 500) para rota inexistente,
// parametro invalido e metodo nao suportado, sempre no formato { erro }. Parametro com o tipo
// errado diz qual e o que ele espera.
@AutoConfigureMockMvc(addFilters = false)
class ErroHttpContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void rotaInexistente_retorna404() throws Exception {
        mockMvc.perform(get("/api/rota-que-nao-existe"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").exists());
    }

    @Test
    void idComTipoInvalido_retorna400() throws Exception {
        mockMvc.perform(get("/api/veiculos/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("O parâmetro 'id' deve ser um número."));
    }

    @Test
    void dataDeFiltroForaDoFormato_retorna400DizendoOFormato() throws Exception {
        mockMvc.perform(get("/api/vendas").param("de", "31/12/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("O parâmetro 'de' deve ser uma data no formato AAAA-MM-DD."));
    }

    @Test
    void numeroPrimitivoComTexto_retorna400() throws Exception {
        mockMvc.perform(get("/api/financeiro/fluxo-mensal").param("meses", "seis"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("O parâmetro 'meses' deve ser um número."));
    }

    @Test
    void metodoNaoSuportado_retorna405() throws Exception {
        mockMvc.perform(patch("/api/veiculos/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.erro").value("Método não suportado para este recurso."));
    }
}
