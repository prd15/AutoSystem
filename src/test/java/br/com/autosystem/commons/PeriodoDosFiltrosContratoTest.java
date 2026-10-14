package br.com.autosystem.commons;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato: toda listagem filtrada por de/ate recusa o periodo invertido (antes devolvia lista
// vazia, como se nao houvesse movimento) e segue aceitando o mesmo dia e um lado so.
@AutoConfigureMockMvc(addFilters = false)
class PeriodoDosFiltrosContratoTest extends IntegracaoTest {

    private static final String PERIODO_INVERTIDO = "A data final não pode ser anterior à data inicial.";

    @Autowired
    MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"/api/vendas", "/api/relatorios", "/api/lancamentos", "/api/comissoes",
            "/api/financeiro/resumo", "/api/financeiro/saidas-por-categoria"})
    void dataInicialDepoisDaFinal_422NoCampoAte(String rota) throws Exception {
        mockMvc.perform(get(rota).param("de", "2026-10-10").param("ate", "2026-10-01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").value(PERIODO_INVERTIDO))
                .andExpect(jsonPath("$.campos.ate").value(PERIODO_INVERTIDO));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/vendas", "/api/relatorios", "/api/lancamentos", "/api/comissoes",
            "/api/financeiro/resumo", "/api/financeiro/saidas-por-categoria"})
    void mesmoDiaOuUmLadoSo_continuaValendo(String rota) throws Exception {
        mockMvc.perform(get(rota).param("de", "2026-10-10").param("ate", "2026-10-10"))
                .andExpect(status().isOk());
        mockMvc.perform(get(rota).param("de", "2026-10-10")).andExpect(status().isOk());
        mockMvc.perform(get(rota).param("ate", "2026-10-01")).andExpect(status().isOk());
    }
}
