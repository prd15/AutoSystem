package br.com.autosystem.funcionario;

import br.com.autosystem.IntegracaoTest;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/funcionarios: POST/GET/PUT, vendedores-ativos, CPF duplicado (409) e 404.
@AutoConfigureMockMvc(addFilters = false)
class FuncionarioContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private String corpo(String nome, String cpf, String cargo, String comissao, String status) {
        return """
                {"nome":"%s","cpf":"%s","telefone":"(34) 99999-1001","email":"%s@x.com",
                 "cargo":"%s","comissao":%s,"status":"%s","data_admissao":"2025-02-10"}
                """.formatted(nome, cpf, nome.toLowerCase().replace(" ", "."), cargo, comissao, status);
    }

    @Test
    void post_criaFuncionario_retorna201ComCamposDoContrato() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Patricia Gomes", "123.456.789-10", "vendedor", "1.50", "ativo")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.cpf").value("12345678910"))
                .andExpect(jsonPath("$.cargo").value("vendedor"))
                .andExpect(jsonPath("$.comissao").isNumber())
                .andExpect(jsonPath("$.status").value("ativo"))
                .andExpect(jsonPath("$.data_admissao").value("2025-02-10"))
                // Vinculo de acesso entra no card B2; por ora o campo vem presente e null.
                .andExpect(jsonPath("$.acesso").value(Matchers.nullValue()));
    }

    @Test
    void post_cargoNaoVendedor_gravaComissaoZero() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Gerente AutoSystem", "567.890.123-54", "gerente", "5.00", "ativo")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comissao").value(0.00));
    }

    @Test
    void get_listaOrdenadaPorNome() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Zeca Silva", "111.444.777-35", "vendedor", "1.50", "ativo")));
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Ana Souza", "123.456.789-10", "vendedor", "1.50", "ativo")));

        mockMvc.perform(get("/api/funcionarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nome").value("Ana Souza"))
                .andExpect(jsonPath("$[1].nome").value("Zeca Silva"));
    }

    @Test
    void getVendedoresAtivos_retornaApenasVendedorAtivo() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Ana Souza", "123.456.789-10", "vendedor", "1.80", "ativo")));
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Bruno Lima", "111.444.777-35", "vendedor", "2.00", "inativo")));
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Carla Dias", "529.982.247-25", "financeiro", "0.00", "ativo")));

        mockMvc.perform(get("/api/funcionarios/vendedores-ativos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nome").value("Ana Souza"))
                .andExpect(jsonPath("$[0].comissao").isNumber())
                .andExpect(jsonPath("$[0].cpf").doesNotExist());
    }

    @Test
    void post_cpfDuplicado_retorna409ComCampoCpf() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Ana Souza", "12345678910", "vendedor", "1.50", "ativo")));

        // Mesmo CPF, agora com mascara -> conflito por digitos.
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Outro Nome", "123.456.789-10", "vendedor", "1.50", "ativo")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.cpf").value("Já existe um funcionário cadastrado com este CPF."));
    }

    @Test
    void put_inexistente_retorna404() throws Exception {
        mockMvc.perform(put("/api/funcionarios/{id}", 999)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Ana Souza", "123.456.789-10", "vendedor", "1.50", "ativo")))
                .andExpect(status().isNotFound());
    }

    @Test
    void post_semNome_retorna422() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("", "123.456.789-10", "vendedor", "1.50", "ativo")))
                .andExpect(status().isUnprocessableEntity());
    }
}
