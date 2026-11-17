package br.com.autosystem.veiculo;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP do recurso veiculos: o status de cada caminho de cada rota e o formato da
// resposta (snake_case, dinheiro numerico, datas yyyy-mm-dd, erro em { erro, campos }).
// Sem o filtro de seguranca: a matriz de acesso fica em AcessoPorRotaContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class VeiculoContratoTest extends IntegracaoTest {

    private static final String DATA = "\\d{4}-\\d{2}-\\d{2}";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    VeiculoRepository repository;

    private Long salvar(String marca, String placa, StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setMarca(marca);
        v.setModelo("Modelo");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setPlaca(placa);
        v.setStatus(status);
        return repository.save(v).getId();
    }

    private String corpo(String placa, String preco) {
        return """
                {"marca":"Honda","modelo":"Civic","ano":2022,"cor":"Prata","quilometragem":1000,
                 "preco":%s,"placa":"%s","status":"disponivel","versao":"EXL",
                 "combustivel":"flex","cambio":"cvt"}""".formatted(preco, placa);
    }

    @Test
    void listar_200_envelopeComItensTotalEResumo() throws Exception {
        salvar("Honda", "ABC1D23", StatusVeiculo.DISPONIVEL);
        salvar("Toyota", "ABC1D24", StatusVeiculo.RESERVADO);

        mockMvc.perform(get("/api/veiculos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.itens[0].preco").isNumber())
                .andExpect(jsonPath("$.itens[0].dias_em_estoque").isNumber())
                .andExpect(jsonPath("$.itens[*].criado_em", everyItem(matchesPattern(DATA))))
                .andExpect(jsonPath("$.itens[0].diasEmEstoque").doesNotExist())
                .andExpect(jsonPath("$.resumo.valor_em_estoque").isNumber())
                .andExpect(jsonPath("$.resumo.por_status.disponivel").value(1))
                .andExpect(jsonPath("$.resumo.por_status.reservado").value(1));
    }

    @Test
    void buscarPorId_200_comTodosOsCampos() throws Exception {
        Long id = salvar("Honda", "ABC1D23", StatusVeiculo.DISPONIVEL);

        mockMvc.perform(get("/api/veiculos/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.marca").value("Honda"))
                .andExpect(jsonPath("$.status").value("disponivel"))
                .andExpect(jsonPath("$.preco").value(100000.0))
                .andExpect(jsonPath("$.criado_em").value(matchesPattern(DATA)))
                .andExpect(jsonPath("$.atualizado_em").value(matchesPattern(DATA)));
    }

    @Test
    void buscarPorId_inexistente_404ComErro() throws Exception {
        mockMvc.perform(get("/api/veiculos/{id}", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }

    @Test
    void marcas_200_distintasEmOrdemAlfabetica() throws Exception {
        salvar("Toyota", "ABC1D23", StatusVeiculo.DISPONIVEL);
        salvar("Honda", "ABC1D24", StatusVeiculo.DISPONIVEL);
        salvar("Honda", "ABC1D25", StatusVeiculo.RESERVADO);

        mockMvc.perform(get("/api/veiculos/marcas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", contains("Honda", "Toyota")));
    }

    @Test
    void vendaveis_200_naoTrazVeiculoVendido() throws Exception {
        salvar("Honda", "ABC1D23", StatusVeiculo.DISPONIVEL);
        salvar("Toyota", "ABC1D24", StatusVeiculo.RESERVADO);
        salvar("Fiat", "ABC1D25", StatusVeiculo.VENDIDO);

        mockMvc.perform(get("/api/veiculos/vendaveis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].status", everyItem(not("vendido"))));
    }

    @Test
    void criar_201_devolveOVeiculoCriado() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo("ABC1D23", "100000.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.preco").value(100000.0))
                .andExpect(jsonPath("$.status").value("disponivel"))
                .andExpect(jsonPath("$.combustivel").value("flex"))
                .andExpect(jsonPath("$.cambio").value("cvt"))
                .andExpect(jsonPath("$.dias_em_estoque").value(0))
                .andExpect(jsonPath("$.criado_em").value(matchesPattern(DATA)));
    }

    @Test
    void criar_corpoVazio_422ComErroPorCampo() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.erro").exists())
                .andExpect(jsonPath("$.campos.marca").exists())
                .andExpect(jsonPath("$.campos.quilometragem").exists())
                .andExpect(jsonPath("$.campos.preco").exists());
    }

    @Test
    void criar_placaDuplicada_409ComCampoPlaca() throws Exception {
        salvar("Honda", "ABC1D23", StatusVeiculo.DISPONIVEL);

        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo("ABC1D23", "90000.00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Já existe um veículo cadastrado com esta placa."))
                .andExpect(jsonPath("$.campos.placa").value("Já existe um veículo cadastrado com esta placa."));
    }

    @Test
    void atualizar_200_devolveOVeiculoAtualizado() throws Exception {
        Long id = salvar("Honda", "ABC1D23", StatusVeiculo.DISPONIVEL);

        mockMvc.perform(put("/api/veiculos/{id}", id).contentType(MediaType.APPLICATION_JSON).content(corpo("ABC1D23", "95000.00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.modelo").value("Civic"))
                .andExpect(jsonPath("$.preco").value(95000.0));
    }

    @Test
    void atualizar_inexistente_404() throws Exception {
        mockMvc.perform(put("/api/veiculos/{id}", 999999).contentType(MediaType.APPLICATION_JSON).content(corpo("ABC1D23", "95000.00")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }

    @Test
    void atualizar_corpoVazio_422() throws Exception {
        Long id = salvar("Honda", "ABC1D23", StatusVeiculo.DISPONIVEL);

        mockMvc.perform(put("/api/veiculos/{id}", id).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos").exists());
    }

    @Test
    void excluir_204_eOVeiculoDeixaDeExistir() throws Exception {
        Long id = salvar("Honda", "ABC1D23", StatusVeiculo.DISPONIVEL);

        mockMvc.perform(delete("/api/veiculos/{id}", id))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/veiculos/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void excluir_inexistente_404() throws Exception {
        mockMvc.perform(delete("/api/veiculos/{id}", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }
}
