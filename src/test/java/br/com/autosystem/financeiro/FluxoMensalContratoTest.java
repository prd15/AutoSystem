package br.com.autosystem.financeiro;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// meses vai de 1 a 36, como na serie de faturamento dos indicadores. Sem teto, meses=100000 segurava
// uma conexao do banco por minutos (reproduzido na varredura: 217 s e 500 no fim).
@AutoConfigureMockMvc(addFilters = false)
class FluxoMensalContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(ints = {1, 6, 36})
    void dentroDaFaixa_200_umaLinhaPorMes(int meses) throws Exception {
        mockMvc.perform(get("/api/financeiro/fluxo-mensal").param("meses", String.valueOf(meses)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(meses));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -5, 37, 100000})
    void foraDaFaixa_400ComAMensagem(int meses) throws Exception {
        mockMvc.perform(get("/api/financeiro/fluxo-mensal").param("meses", String.valueOf(meses)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("O parâmetro 'meses' deve estar entre 1 e 36"));
    }
}
