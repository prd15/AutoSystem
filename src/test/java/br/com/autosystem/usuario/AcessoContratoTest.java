package br.com.autosystem.usuario;

import br.com.autosystem.IntegracaoTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de POST /api/funcionarios/{id}/acesso (card B2) e do bloco 'acesso' na listagem.
@AutoConfigureMockMvc(addFilters = false)
class AcessoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private long criarFuncionario(String nome, String cpf) throws Exception {
        String body = """
                {"nome":"%s","cpf":"%s","telefone":"(34) 99999-1001","email":null,
                 "cargo":"vendedor","comissao":1.50,"status":"ativo","data_admissao":"2025-02-10"}
                """.formatted(nome, cpf);
        String resp = mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(resp, "$.id")).longValue();
    }

    private String acesso(String email, String senha, String perfil) {
        return """
                {"email":"%s","senha":"%s","perfil":"%s","ativo":true}
                """.formatted(email, senha, perfil);
    }

    @Test
    void post_criaAcesso_retorna201SemSenha_eComPerfilMinusculo() throws Exception {
        long id = criarFuncionario("Ana Souza", "123.456.789-09");

        mockMvc.perform(post("/api/funcionarios/{id}/acesso", id).contentType(MediaType.APPLICATION_JSON)
                        .content(acesso("ana@autosystem.com.br", "123456", "vendedor")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ana@autosystem.com.br"))
                .andExpect(jsonPath("$.perfil").value("vendedor"))
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.senha").doesNotExist());
    }

    @Test
    void get_funcionarios_aposCriarAcesso_populaOBloco() throws Exception {
        long id = criarFuncionario("Ana Souza", "123.456.789-09");
        mockMvc.perform(post("/api/funcionarios/{id}/acesso", id).contentType(MediaType.APPLICATION_JSON)
                .content(acesso("ana@autosystem.com.br", "123456", "vendedor")));

        mockMvc.perform(get("/api/funcionarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].acesso.email").value("ana@autosystem.com.br"))
                .andExpect(jsonPath("$[0].acesso.perfil").value("vendedor"))
                .andExpect(jsonPath("$[0].acesso.ativo").value(true));
    }

    @Test
    void post_funcionarioInexistente_retorna404() throws Exception {
        mockMvc.perform(post("/api/funcionarios/{id}/acesso", 999).contentType(MediaType.APPLICATION_JSON)
                        .content(acesso("x@autosystem.com.br", "123456", "vendedor")))
                .andExpect(status().isNotFound());
    }

    @Test
    void post_segundoAcessoParaOMesmoFuncionario_retorna409() throws Exception {
        long id = criarFuncionario("Ana Souza", "123.456.789-09");
        mockMvc.perform(post("/api/funcionarios/{id}/acesso", id).contentType(MediaType.APPLICATION_JSON)
                .content(acesso("ana@autosystem.com.br", "123456", "vendedor")));

        mockMvc.perform(post("/api/funcionarios/{id}/acesso", id).contentType(MediaType.APPLICATION_JSON)
                        .content(acesso("ana2@autosystem.com.br", "123456", "vendedor")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este funcionário já possui acesso ao sistema."));
    }

    @Test
    void post_emailJaUsado_retorna409ComCampoEmail() throws Exception {
        long a = criarFuncionario("Ana Souza", "123.456.789-09");
        long b = criarFuncionario("Bruno Lima", "111.444.777-35");
        mockMvc.perform(post("/api/funcionarios/{id}/acesso", a).contentType(MediaType.APPLICATION_JSON)
                .content(acesso("dup@autosystem.com.br", "123456", "vendedor")));

        mockMvc.perform(post("/api/funcionarios/{id}/acesso", b).contentType(MediaType.APPLICATION_JSON)
                        .content(acesso("dup@autosystem.com.br", "123456", "vendedor")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.email").value("Este e-mail já está sendo utilizado por outro usuário."));
    }

    @Test
    void post_senhaCurta_retorna422ComCampoSenha() throws Exception {
        long id = criarFuncionario("Ana Souza", "123.456.789-09");
        mockMvc.perform(post("/api/funcionarios/{id}/acesso", id).contentType(MediaType.APPLICATION_JSON)
                        .content(acesso("ana@autosystem.com.br", "123", "vendedor")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.senha").value("A senha inicial deve ter pelo menos 6 caracteres."));
    }

    @Test
    void post_semEmail_retorna422ComCampoEmail() throws Exception {
        long id = criarFuncionario("Ana Souza", "123.456.789-09");
        mockMvc.perform(post("/api/funcionarios/{id}/acesso", id).contentType(MediaType.APPLICATION_JSON)
                        .content(acesso("", "123456", "vendedor")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.email").value("Informe o e-mail de acesso."));
    }
}
