package br.com.autosystem.parceiro;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/parceiros: cadastro, edicao, filtros e as regras de nome, tipo e CNPJ. Quem pode o que
// (so admin escreve) esta na matriz do AcessoPorRotaContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class ParceiroContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void criar_comCnpjComMascara_gravaSoOsCaracteres_eNasceAtivo() throws Exception {
        criar("""
                {"nome":"  Banco Horizonte  ","tipo":"banco","cnpj":"12.345.678/0001-95"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.nome").value("Banco Horizonte"))
                .andExpect(jsonPath("$.tipo").value("banco"))
                .andExpect(jsonPath("$.cnpj").value("12345678000195"))
                .andExpect(jsonPath("$.ativo").value(true));
    }

    // CNPJ alfanumerico da Receita (jul/2026): 12 letras ou numeros e 2 digitos.
    @Test
    void criar_comCnpjAlfanumerico_aceitaEmMaiusculo() throws Exception {
        criar("""
                {"nome":"Consórcio Aurora","tipo":"administradora","cnpj":"12.abc.345/01de-35"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cnpj").value("12ABC34501DE35"));
    }

    @Test
    void criar_semNomeOuTipo_retorna422PorCampo() throws Exception {
        criar("{\"nome\":\" \"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.nome").value("Informe o nome do parceiro."))
                .andExpect(jsonPath("$.campos.tipo").value("Informe o tipo do parceiro (banco ou administradora)."));
    }

    @Test
    void criar_tipoInvalido_retorna422NoCampo() throws Exception {
        criar("{\"nome\":\"X\",\"tipo\":\"seguradora\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.tipo").exists());
    }

    @Test
    void criar_cnpjComTamanhoErrado_retorna422() throws Exception {
        criar("""
                {"nome":"Banco Curto","tipo":"banco","cnpj":"123.456"}""")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.cnpj")
                        .value("CNPJ inválido: informe os 14 caracteres (ex.: 12.345.678/0001-90)."));
    }

    @Test
    void criar_mesmoNomeEMesmoTipo_retorna409_masOutroTipoPode() throws Exception {
        criar("{\"nome\":\"Aurora\",\"tipo\":\"banco\"}").andExpect(status().isCreated());

        criar("{\"nome\":\"AURORA\",\"tipo\":\"banco\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.nome").value("Já existe um banco parceiro com este nome."));
        criar("{\"nome\":\"Aurora\",\"tipo\":\"administradora\"}").andExpect(status().isCreated());
    }

    @Test
    void criar_cnpjRepetido_retorna409() throws Exception {
        criar("{\"nome\":\"Banco A\",\"tipo\":\"banco\",\"cnpj\":\"12345678000195\"}").andExpect(status().isCreated());

        criar("{\"nome\":\"Consórcio B\",\"tipo\":\"administradora\",\"cnpj\":\"12.345.678/0001-95\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.cnpj").value("Já existe um parceiro com este CNPJ."));
    }

    @Test
    void atualizar_inativaEMudaONome_eManterOProprioNomeECnpjVale() throws Exception {
        Long id = id(criar("{\"nome\":\"Banco Sul\",\"tipo\":\"banco\",\"cnpj\":\"12345678000195\"}"));

        mockMvc.perform(put("/api/parceiros/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Banco Sul\",\"tipo\":\"banco\",\"cnpj\":\"12345678000195\",\"ativo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));
        mockMvc.perform(put("/api/parceiros/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Banco Sul S.A.\",\"tipo\":\"banco\",\"cnpj\":\"\",\"ativo\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Banco Sul S.A."))
                .andExpect(jsonPath("$.cnpj").doesNotExist())
                .andExpect(jsonPath("$.ativo").value(true));
    }

    // Banco com contrato nao vira administradora: o contrato ficaria com um parceiro do tipo errado.
    @Test
    void atualizar_tipoDeParceiroEmUso_retorna409_masInativarPode() throws Exception {
        Long banco = bancoParceiro();
        Long cliente = jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone) VALUES ('Cliente', '52998224725', '34999990000') RETURNING id""",
                Long.class);
        Long veiculo = jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00) RETURNING id""", Long.class);
        jdbc.update("""
                INSERT INTO financiamentos (cliente_id, veiculo_id, banco_id, valor_veiculo, entrada, valor_financiado,
                    parcelas, taxa_mensal, valor_parcela, valor_total_financiamento, inicio, status)
                VALUES (?, ?, ?, 100000.00, 20000.00, 80000.00, 48, 0.0189, 2400.00, 115200.00, CURRENT_DATE + 10,
                    'em_analise')""", cliente, veiculo, banco);

        mockMvc.perform(put("/api/parceiros/{id}", banco).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Banco Parceiro\",\"tipo\":\"administradora\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.tipo").value("Este parceiro já está em uso e não pode mudar de tipo."));
        mockMvc.perform(put("/api/parceiros/{id}", banco).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Banco Parceiro\",\"tipo\":\"banco\",\"ativo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    void atualizar_paraNomeDeOutro_retorna409() throws Exception {
        criar("{\"nome\":\"Banco Norte\",\"tipo\":\"banco\"}").andExpect(status().isCreated());
        Long id = id(criar("{\"nome\":\"Banco Leste\",\"tipo\":\"banco\"}"));

        mockMvc.perform(put("/api/parceiros/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"banco norte\",\"tipo\":\"banco\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void atualizar_eBuscar_inexistente_retorna404() throws Exception {
        mockMvc.perform(put("/api/parceiros/{id}", 999999).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"X\",\"tipo\":\"banco\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Parceiro não encontrado."));
        mockMvc.perform(get("/api/parceiros/{id}", 999999)).andExpect(status().isNotFound());
    }

    @Test
    void listar_porOrdemDeNome_eFiltrandoPorTipoEAtivo() throws Exception {
        criar("{\"nome\":\"Itaú\",\"tipo\":\"banco\"}");
        criar("{\"nome\":\"Banco do Brasil\",\"tipo\":\"banco\",\"ativo\":false}");
        criar("{\"nome\":\"Consórcio Aurora\",\"tipo\":\"administradora\"}");

        mockMvc.perform(get("/api/parceiros"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].nome").value("Banco do Brasil"));
        mockMvc.perform(get("/api/parceiros").param("tipo", "banco").param("ativo", "true"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nome").value("Itaú"));
        mockMvc.perform(get("/api/parceiros").param("tipo", "administradora"))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/parceiros").param("tipo", "seguradora")).andExpect(status().isBadRequest());
    }

    private ResultActions criar(String corpo) throws Exception {
        return mockMvc.perform(post("/api/parceiros").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private Long id(ResultActions criado) throws Exception {
        String json = criado.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return Long.valueOf(json.replaceAll("^\\{\"id\":(\\d+).*$", "$1"));
    }
}
