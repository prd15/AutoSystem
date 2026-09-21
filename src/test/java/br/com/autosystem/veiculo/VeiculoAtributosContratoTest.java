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

    // Valor fora da lista de um enum e erro de CAMPO: 422 com "campos", como as demais validacoes.
    // Antes caia no 400 generico de JSON malformado e o front nao sabia qual campo destacar.
    @Test
    void combustivelForaDaLista_retorna422ComCampo() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo("plutonio", "automatico")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").exists())
                .andExpect(jsonPath("$.campos.combustivel")
                        .value("Valor inválido. Valores aceitos: gasolina, etanol, flex, diesel, hibrido, eletrico."));
    }

    @Test
    void cambioForaDaLista_retorna422ComCampo() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo("flex", "turbo")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.cambio")
                        .value("Valor inválido. Valores aceitos: manual, automatico, automatizado, cvt."));
    }

    @Test
    void statusForaDaLista_retorna422ComCampo() throws Exception {
        String corpo = """
                {"marca":"Honda","modelo":"Civic","ano":2022,"cor":"Prata","quilometragem":1000,                "preco":100000.00,"placa":"ABC1D23","status":"encalhado"}""";

        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status")
                        .value("Valor inválido. Valores aceitos: disponivel, reservado, vendido."));
    }

    // JSON realmente quebrado continua 400: os dois casos deixaram de ser indistinguiveis.
    @Test
    void jsonMalformado_continua400() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marca\":\"Honda\",")) 
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("JSON malformado ou valor de campo inválido."));
    }
}
