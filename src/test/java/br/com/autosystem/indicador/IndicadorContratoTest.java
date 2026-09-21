package br.com.autosystem.indicador;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato: 'meses' do faturamento-mensal validado entre 1 e 36 -> 400 fora da faixa.
// Sem o filtro de seguranca, como nos demais *ContratoTest: aqui se testa a validacao do
// parametro, nao a matriz de acesso (essa fica em AcessoMatrizContratoTest).
@AutoConfigureMockMvc(addFilters = false)
class IndicadorContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void faturamentoMensal_mesesAcimaDe36_retorna400() throws Exception {
        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "100000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").exists());
    }

    @Test
    void faturamentoMensal_mesesNegativo_retorna400() throws Exception {
        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "-5"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void faturamentoMensal_dentroDaFaixa_retorna200() throws Exception {
        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "6"))
                .andExpect(status().isOk());
    }
}
