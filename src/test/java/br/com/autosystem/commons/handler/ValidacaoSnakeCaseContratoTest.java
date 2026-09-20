package br.com.autosystem.commons.handler;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato: os erros de validacao (422) trazem as chaves de 'campos' em snake_case,
// como o formulario do front espera (veiculo_id, valor_venda, forma_pagamento...).
@AutoConfigureMockMvc(addFilters = false)
class ValidacaoSnakeCaseContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void vendaSemCampos_retorna422_comChavesEmSnakeCase() throws Exception {
        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.veiculo_id").exists())
                .andExpect(jsonPath("$.campos.cliente_id").exists())
                .andExpect(jsonPath("$.campos.valor_venda").exists())
                .andExpect(jsonPath("$.campos.data_venda").exists())
                .andExpect(jsonPath("$.campos.forma_pagamento").exists());
    }
}
