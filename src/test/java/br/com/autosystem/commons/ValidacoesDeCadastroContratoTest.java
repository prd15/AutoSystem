package br.com.autosystem.commons;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP das validacoes de cadastro de cliente e de veiculo (as de funcionario estao em
// FuncionarioContratoTest): status 422 e a mensagem no campo, que e o que a tela mostra.
@AutoConfigureMockMvc(addFilters = false)
class ValidacoesDeCadastroContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private String cliente(String nome) {
        return """
                {"nome":"%s","cpf":"529.982.247-25","telefone":"(34) 99999-0000","email":"ana@x.com"}"""
                .formatted(nome);
    }

    private String veiculo(long quilometragem) {
        return """
                {"marca":"Honda","modelo":"Civic","ano":2021,"cor":"Prata","quilometragem":%d,
                 "preco":129900.00,"placa":"ABC1D23","status":"disponivel"}""".formatted(quilometragem);
    }

    @Test
    void cliente_nomeComNumero_retorna422NoCampoNome() throws Exception {
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON)
                        .content(cliente("Maria 2")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.nome").value("O nome não pode conter números nem símbolos"));
    }

    @Test
    void cliente_nomeComAcentoEApostrofo_retorna201_eEdicaoSegueAMesmaRegra() throws Exception {
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON)
                        .content(cliente("João D'Ávila")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("João D'Ávila"));

        Long id = jdbc.queryForObject("SELECT id FROM clientes WHERE cpf = '52998224725'", Long.class);
        mockMvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(cliente("João 3")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.nome").value("O nome não pode conter números nem símbolos"));
    }

    @Test
    void veiculo_quilometragemAcimaDoTeto_retorna422NoCampoQuilometragem() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON)
                        .content(veiculo(123_456_789)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.quilometragem")
                        .value("A quilometragem deve ser de no máximo 9.999.999 km"));
    }

    @Test
    void veiculo_quilometragemNoTeto_retorna201() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON)
                        .content(veiculo(9_999_999)))
                .andExpect(status().isCreated());
    }
}
