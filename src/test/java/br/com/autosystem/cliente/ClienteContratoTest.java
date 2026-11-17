package br.com.autosystem.cliente;

import br.com.autosystem.IntegracaoTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP do recurso clientes: o status de cada caminho de cada rota e o formato da
// resposta (snake_case, derivados compras/total_gasto/ultima_compra, datas yyyy-mm-dd, erro em
// { erro, campos }). Sem o filtro de seguranca: a matriz de acesso fica em AcessoPorRotaContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class ClienteContratoTest extends IntegracaoTest {

    private static final String DATA = "\\d{4}-\\d{2}-\\d{2}";

    @Autowired
    MockMvc mockMvc;

    private String corpo(String nome, String cpf) {
        return """
                {"nome":"%s","cpf":"%s","telefone":"(34) 99999-0000","email":"cliente@email.com"}"""
                .formatted(nome, cpf);
    }

    private Long cadastrar(String nome, String cpf) throws Exception {
        String json = mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(corpo(nome, cpf)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void listar_200_comDerivadosEmSnakeCase() throws Exception {
        cadastrar("Ana Souza", "529.982.247-25");

        mockMvc.perform(get("/api/clientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nome").value("Ana Souza"))
                .andExpect(jsonPath("$[0].cpf").value("52998224725"))
                .andExpect(jsonPath("$[0].criado_em").value(matchesPattern(DATA)))
                .andExpect(jsonPath("$[0].compras").value(0))
                .andExpect(jsonPath("$[0].total_gasto").isNumber())
                .andExpect(jsonPath("$[0].ultima_compra").doesNotExist())
                .andExpect(jsonPath("$[0].totalGasto").doesNotExist());
    }

    @Test
    void buscarPorId_200_comTodosOsCampos() throws Exception {
        Long id = cadastrar("Ana Souza", "529.982.247-25");

        mockMvc.perform(get("/api/clientes/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Ana Souza"))
                .andExpect(jsonPath("$.telefone").value("(34) 99999-0000"))
                .andExpect(jsonPath("$.email").value("cliente@email.com"))
                .andExpect(jsonPath("$.compras").value(0))
                .andExpect(jsonPath("$.total_gasto").value(0.0));
    }

    @Test
    void buscarPorId_inexistente_404ComErro() throws Exception {
        mockMvc.perform(get("/api/clientes/{id}", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Cliente não encontrado."));
    }

    @Test
    void cadastrar_201_devolveOClienteComDerivadosZerados() throws Exception {
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(corpo("Ana Souza", "529.982.247-25")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.cpf").value("52998224725"))
                .andExpect(jsonPath("$.compras").value(0))
                .andExpect(jsonPath("$.total_gasto").isNumber());
    }

    @Test
    void cadastrar_corpoVazio_422ComErroPorCampo() throws Exception {
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").exists())
                .andExpect(jsonPath("$.campos.nome").exists())
                .andExpect(jsonPath("$.campos.cpf").exists())
                .andExpect(jsonPath("$.campos.telefone").exists());
    }

    @Test
    void atualizar_200_devolveOClienteAtualizado() throws Exception {
        Long id = cadastrar("Ana Souza", "529.982.247-25");

        mockMvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Ana Souza Lima", "529.982.247-25")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Ana Souza Lima"));
    }

    @Test
    void atualizar_inexistente_404() throws Exception {
        mockMvc.perform(put("/api/clientes/{id}", 999999).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Ana Souza", "529.982.247-25")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Cliente não encontrado."));
    }

    @Test
    void atualizar_comCpfDeOutroCliente_409ComCampoCpf() throws Exception {
        cadastrar("Ana Souza", "529.982.247-25");
        Long bruno = cadastrar("Bruno Lima", "111.444.777-35");

        mockMvc.perform(put("/api/clientes/{id}", bruno).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Bruno Lima", "529.982.247-25")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.cpf").value("Já existe um cliente com este CPF."));
    }

    @Test
    void atualizar_corpoVazio_422() throws Exception {
        Long id = cadastrar("Ana Souza", "529.982.247-25");

        mockMvc.perform(put("/api/clientes/{id}", id).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.nome").exists());
    }
}
