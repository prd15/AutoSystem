package br.com.autosystem.cliente;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato: o JSON de cliente traz os campos derivados (compras, total_gasto, ultima_compra),
// em snake_case, mesmo para cliente sem compra.
@AutoConfigureMockMvc(addFilters = false)
class ClienteDerivadosContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void listagem_tradCamposDerivados_paraClienteSemCompra() throws Exception {
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Ana Souza\",\"cpf\":\"529.982.247-25\",\"telefone\":\"(34) 99999-0000\",\"email\":\"ana@x.com\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/clientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].compras").value(0))
                .andExpect(jsonPath("$[0].total_gasto").isNumber());
        // ultima_compra vem presente como null (record sempre inclui o campo); valor coberto
        // no ClienteServiceIntegrationTest.
    }
}
