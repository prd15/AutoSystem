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

// Contrato: valor com o tipo errado num campo do corpo (data fora do formato, texto onde vai numero)
// e erro de campo como os demais -> 422 com a chave em snake_case. So o JSON quebrado (ou com o tipo
// errado na raiz, sem campo para apontar) continua 400.
@AutoConfigureMockMvc(addFilters = false)
class TipoErradoNoCorpoContratoTest extends IntegracaoTest {

    private static final String DADOS_INVALIDOS = "Verifique os campos destacados e tente novamente.";

    @Autowired
    MockMvc mockMvc;

    @Test
    void textoEmCampoNumerico_422NoCampo() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content("""
                        {"marca":"Honda","modelo":"Civic","ano":"dois mil e vinte","cor":"Prata",
                         "quilometragem":1000,"preco":"cem mil","placa":"TIP1E23","status":"disponivel"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").value(DADOS_INVALIDOS))
                .andExpect(jsonPath("$.campos.ano").value("Informe um número."));
    }

    @Test
    void dataForaDoFormatoOuInexistente_422NoCampoEmSnakeCase() throws Exception {
        for (String data : new String[]{"31/12/2026", "2026-02-30"}) {
            mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("""
                            {"veiculo_id":1,"cliente_id":1,"vendedor":"Alan Ferreira","valor_venda":1000.00,
                             "data_venda":"%s","forma_pagamento":"avista"}""".formatted(data)))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.campos.data_venda").value("Informe uma data no formato AAAA-MM-DD."));
        }
    }

    @Test
    void textoEmCampoBooleano_422NoCampo() throws Exception {
        mockMvc.perform(post("/api/funcionarios/1/acesso").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"conta@autosystem.com.br","senha":"123456","ativo":"talvez"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.ativo").value("Informe true ou false."));
    }

    @Test
    void objetoEmCampoDeTexto_422ValorInvalido() throws Exception {
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nome":{"primeiro":"Ana"},"cpf":"529.982.247-25","telefone":"(34) 99999-0000"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.nome").value("Valor inválido."));
    }

    @Test
    void jsonQuebradoOuComTipoErradoNaRaiz_continua400() throws Exception {
        for (String corpo : new String[]{"{\"preco\": ", "[]"}) {
            mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.erro").value("JSON malformado ou valor de campo inválido."))
                    .andExpect(jsonPath("$.campos").doesNotExist());
        }
    }
}
