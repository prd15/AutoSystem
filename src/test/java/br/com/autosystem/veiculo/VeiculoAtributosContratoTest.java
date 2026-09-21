package br.com.autosystem.veiculo;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato dos novos atributos do veiculo: versao/combustivel/cambio vão e voltam em minusculo;
// valor de combustivel/cambio fora da lista -> 400.
@AutoConfigureMockMvc(addFilters = false)
class VeiculoAtributosContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private String corpo(String combustivel, String cambio) {
        return """
                {"marca":"Honda","modelo":"Civic","ano":2022,"cor":"Prata","quilometragem":1000,\
                "preco":100000.00,"placa":"ABC1D23","status":"disponivel",\
                "versao":"EXL Touring","combustivel":"%s","cambio":"%s"}""".formatted(combustivel, cambio);
    }

    @Test
    void criaComVersaoCombustivelCambio_eDevolveEmMinusculo() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo("flex", "automatico")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versao").value("EXL Touring"))
                .andExpect(jsonPath("$.combustivel").value("flex"))
                .andExpect(jsonPath("$.cambio").value("automatico"));
    }

    @Test
    void combustivelForaDaLista_retorna400() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo("plutonio", "automatico")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").exists());
    }
}
