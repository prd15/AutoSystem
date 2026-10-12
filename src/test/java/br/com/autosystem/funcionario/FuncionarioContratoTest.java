package br.com.autosystem.funcionario;

import br.com.autosystem.IntegracaoTest;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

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
                        .content(corpo("Patricia Gomes", "123.456.789-09", "vendedor", "1.50", "ativo")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.cpf").value("12345678909"))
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
                        .content(corpo("Gerente AutoSystem", "567.890.123-03", "gerente", "5.00", "ativo")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comissao").value(0.00));
    }

    @Test
    void get_listaOrdenadaPorNome() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Zeca Silva", "111.444.777-35", "vendedor", "1.50", "ativo")));
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Ana Souza", "123.456.789-09", "vendedor", "1.50", "ativo")));

        mockMvc.perform(get("/api/funcionarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nome").value("Ana Souza"))
                .andExpect(jsonPath("$[1].nome").value("Zeca Silva"));
    }

    @Test
    void getVendedoresAtivos_retornaApenasVendedorAtivo() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Ana Souza", "123.456.789-09", "vendedor", "1.80", "ativo")));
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
                .content(corpo("Ana Souza", "12345678909", "vendedor", "1.50", "ativo")));

        // Mesmo CPF, agora com mascara -> conflito por digitos.
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Outro Nome", "123.456.789-09", "vendedor", "1.50", "ativo")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.cpf").value("Já existe um funcionário cadastrado com este CPF."));
    }

    @Test
    void put_inexistente_retorna404() throws Exception {
        mockMvc.perform(put("/api/funcionarios/{id}", 999)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Ana Souza", "123.456.789-09", "vendedor", "1.50", "ativo")))
                .andExpect(status().isNotFound());
    }

    @Test
    void post_semNome_retorna422() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("", "123.456.789-09", "vendedor", "1.50", "ativo")))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- validacoes de cadastro sugeridas pelo QA ----

    private String corpoCom(String nome, String cpf, String telefone, String comissao, String dataAdmissao) {
        return """
                {"nome":"%s","cpf":"%s","telefone":"%s","cargo":"vendedor","comissao":%s,
                 "status":"ativo","data_admissao":"%s"}
                """.formatted(nome, cpf, telefone, comissao, dataAdmissao);
    }

    @Test
    void post_cpfComDigitoVerificadorErrado_retorna422NoCampoCpf() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Ana Souza", "123.456.789-10", "vendedor", "1.50", "ativo")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.cpf").value("CPF inválido"));
    }

    @Test
    void post_nomeComNumero_retorna422NoCampoNome() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoCom("Vendedor 2", "123.456.789-09", "(34) 99999-1001", "1.50", "2025-02-10")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.nome").value("O nome não pode conter números nem símbolos"));
    }

    @Test
    void post_telefoneSemDdd_retorna422NoCampoTelefone() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoCom("Ana Souza", "123.456.789-09", "99999-1001", "1.50", "2025-02-10")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.telefone").value("O telefone deve ter DDD e 10 ou 11 dígitos"));
    }

    @Test
    void post_comissaoAcimaDe100_retorna422NoCampoComissao() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoCom("Ana Souza", "123.456.789-09", "(34) 99999-1001", "500", "2025-02-10")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.comissao").value("A comissão não pode passar de 100%"));
    }

    @Test
    void post_dataDeAdmissaoFutura_retorna422NoCampoDataAdmissao() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoCom("Ana Souza", "123.456.789-09", "(34) 99999-1001", "1.50",
                                LocalDate.now().plusDays(2).toString())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_admissao").value("A data de admissão não pode ser futura"));
    }

    // Erro de digitacao no ano (0202 em vez de 2022).
    @Test
    void post_dataDeAdmissaoAntesDe1950_retorna422NoCampoDataAdmissao() throws Exception {
        mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON)
                        .content(corpoCom("Ana Souza", "123.456.789-09", "(34) 99999-1001", "1.50", "0202-02-10")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_admissao")
                        .value("A data de admissão deve ser a partir de 01/01/1950."));
    }

    // Funcionario cadastrado antes da regra do digito, com CPF invalido no banco: a tela reenvia o
    // CPF gravado ao editar ou inativar, e isso precisa continuar passando.
    @Test
    void put_cadastroAntigoComCpfInvalido_continuaEditavel_masNaoTrocaParaOutroInvalido() throws Exception {
        Long id = jdbc.queryForObject("""
                INSERT INTO funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES ('Ana Souza', '12345678910', '(34) 99999-1001', 'vendedor', 1.50, 'ativo', DATE '2025-02-10')
                RETURNING id""", Long.class);

        mockMvc.perform(put("/api/funcionarios/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Ana Souza", "123.456.789-10", "vendedor", "1.50", "inativo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("inativo"))
                .andExpect(jsonPath("$.cpf").value("12345678910"));

        mockMvc.perform(put("/api/funcionarios/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("Ana Souza", "234.567.890-21", "vendedor", "1.50", "inativo")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.cpf").value("CPF inválido"));
    }
}
