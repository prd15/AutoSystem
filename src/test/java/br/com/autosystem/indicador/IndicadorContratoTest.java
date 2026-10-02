package br.com.autosystem.indicador;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.RotuloMes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.YearMonth;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato: 'meses' do faturamento-mensal validado entre 1 e 36 -> 400 fora da faixa; cada
// ponto da serie traz mes, rotulo, faturamento e vendas.
// Sem o filtro de seguranca, como nos demais *ContratoTest: aqui se testa a validacao do
// parametro, nao a matriz de acesso (essa fica em AcessoMatrizContratoTest).
@AutoConfigureMockMvc(addFilters = false)
class IndicadorContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    Clock clock;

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

    @Test
    void faturamentoMensal_cadaPontoTrazRotuloDoMes() throws Exception {
        String mesAtual = YearMonth.now(clock).toString();

        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[5].mes").value(mesAtual))
                .andExpect(jsonPath("$[5].rotulo").value(RotuloMes.de(mesAtual)))
                .andExpect(jsonPath("$[*].rotulo", everyItem(matchesPattern("[a-z]{3}"))))
                .andExpect(jsonPath("$[0].faturamento").exists())
                .andExpect(jsonPath("$[0].vendas").exists());
    }
}
