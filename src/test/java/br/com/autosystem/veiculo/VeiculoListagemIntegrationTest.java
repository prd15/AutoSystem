package br.com.autosystem.veiculo;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato do GET /api/veiculos: ordenacao (ordem/dir), filtro vendavel e 400 para ordem invalida.
@AutoConfigureMockMvc(addFilters = false)
class VeiculoListagemIntegrationTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    VeiculoRepository repository;

    private void salvar(String marca, StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setMarca(marca);
        v.setModelo("Modelo");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setStatus(status);
        repository.save(v);
    }

    private void seed() {
        salvar("Honda", StatusVeiculo.DISPONIVEL);
        salvar("Chevrolet", StatusVeiculo.DISPONIVEL);
        salvar("Fiat", StatusVeiculo.RESERVADO);
        salvar("Toyota", StatusVeiculo.VENDIDO);
    }

    @Test
    void ordenaPorVeiculo_ascendente_porMarcaEModelo() throws Exception {
        seed();
        mockMvc.perform(get("/api/veiculos").param("ordem", "veiculo").param("dir", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].marca").value("Chevrolet"))
                .andExpect(jsonPath("$.itens[1].marca").value("Fiat"))
                .andExpect(jsonPath("$.itens[2].marca").value("Honda"))
                .andExpect(jsonPath("$.itens[3].marca").value("Toyota"));
    }

    @Test
    void filtroVendavel_excluiVendidos() throws Exception {
        seed();
        mockMvc.perform(get("/api/veiculos").param("vendavel", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.itens[?(@.marca=='Toyota')]").isEmpty());
    }

    @Test
    void ordemInvalida_retorna400() throws Exception {
        mockMvc.perform(get("/api/veiculos").param("ordem", "coluna-que-nao-existe"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").exists());
    }
}
