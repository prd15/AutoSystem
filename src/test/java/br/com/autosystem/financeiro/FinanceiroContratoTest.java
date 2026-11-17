package br.com.autosystem.financeiro;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.Fuso;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP de /api/financeiro/resumo e /saidas-por-categoria: status 200, nomes em snake_case
// (a_receber, previsto_entradas...) e dinheiro numerico. O periodo invalido fica em
// PeriodoDosFiltrosContratoTest e o fluxo mensal em FluxoMensalContratoTest.
// Sem o filtro de seguranca: a matriz de acesso fica em AcessoPorRotaContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class FinanceiroContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private final String hoje = LocalDate.now(Fuso.PADRAO).toString();

    private void lancar(String tipo, String categoria, String descricao, String valor, String status, String forma)
            throws Exception {
        String formaJson = forma == null ? "null" : "\"" + forma + "\"";
        mockMvc.perform(post("/api/lancamentos").contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipo":"%s","categoria":"%s","descricao":"%s","valor":%s,"data":"%s","status":"%s","forma":%s,"veiculo_id":null}
                        """.formatted(tipo, categoria, descricao, valor, hoje, status, formaJson)))
                .andExpect(status().isCreated());
    }

    @BeforeEach
    void lancamentosDoDia() throws Exception {
        lancar("entrada", "oficina", "Revisão de cliente", "1000.00", "pago", "pix");
        lancar("saida", "despesa_fixa", "Aluguel da loja", "300.00", "pago", "boleto");
        lancar("saida", "marketing", "Anúncio no jornal", "200.00", "pendente", null);
    }

    @Test
    void resumo_200_comTodosOsTotaisEmSnakeCaseENumericos() throws Exception {
        mockMvc.perform(get("/api/financeiro/resumo").param("de", hoje).param("ate", hoje))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entradas").value(1000.0))
                .andExpect(jsonPath("$.saidas").value(300.0))
                .andExpect(jsonPath("$.saldo").value(700.0))
                .andExpect(jsonPath("$.a_receber").value(0.0))
                .andExpect(jsonPath("$.a_pagar").value(200.0))
                .andExpect(jsonPath("$.pendentes").value(1))
                .andExpect(jsonPath("$.atrasados").value(0))
                .andExpect(jsonPath("$.previsto_entradas").value(1000.0))
                .andExpect(jsonPath("$.previsto_saidas").value(500.0))
                .andExpect(jsonPath("$.aReceber").doesNotExist());
    }

    @Test
    void resumo_semPeriodo_200() throws Exception {
        mockMvc.perform(get("/api/financeiro/resumo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo").isNumber());
    }

    @Test
    void saidasPorCategoria_200_soAsPagasDoPeriodoEmOrdemDeValor() throws Exception {
        lancar("saida", "impostos", "Imposto municipal", "450.00", "pago", "boleto");

        mockMvc.perform(get("/api/financeiro/saidas-por-categoria").param("de", hoje).param("ate", hoje))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].categoria").value("impostos"))
                .andExpect(jsonPath("$[0].valor").value(450.0))
                .andExpect(jsonPath("$[1].categoria").value("despesa_fixa"))
                .andExpect(jsonPath("$[1].valor").value(300.0));
    }
}
