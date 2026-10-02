package br.com.autosystem.relatorio;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato do GET /api/relatorios com o filtro de seguranca LIGADO: formato do JSON (snake_case,
// dinheiro como numero), validacao das datas e acesso so para admin e gerente.
@AutoConfigureMockMvc
class RelatorioContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_recebeOFormatoDaTela() throws Exception {
        Long ana = vendedorAtivo("Ana");
        Long veiculo = jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, 'vendido') RETURNING id""", Long.class);
        Long cliente = jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone) VALUES ('Cliente', '52998224725', '34999990000')
                RETURNING id""", Long.class);
        jdbc.update("""
                INSERT INTO vendas (veiculo_id, cliente_id, vendedor_id, valor_venda, data_venda, forma_pagamento)
                VALUES (?, ?, ?, 95000.00, DATE '2026-09-10', 'avista')""", veiculo, cliente, ana);

        mockMvc.perform(get("/api/relatorios").param("de", "2026-09-01").param("ate", "2026-09-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendas").value(1))
                .andExpect(jsonPath("$.faturamento").value(95000.00))
                .andExpect(jsonPath("$.ticket_medio").value(95000.00))
                .andExpect(jsonPath("$.veiculos_em_estoque").value(0))
                .andExpect(jsonPath("$.valor_estoque").value(0))
                .andExpect(jsonPath("$.ranking", hasSize(1)))
                .andExpect(jsonPath("$.ranking[0].vendedor_id").value(ana))
                .andExpect(jsonPath("$.ranking[0].nome").value("Ana"))
                .andExpect(jsonPath("$.ranking[0].quantidade").value(1))
                .andExpect(jsonPath("$.ranking[0].total").value(95000.00))
                .andExpect(jsonPath("$.ranking[0].comissao").value(1.50))
                .andExpect(jsonPath("$.por_pagamento", hasSize(3)))
                .andExpect(jsonPath("$.por_pagamento[0].forma").value("avista"))
                .andExpect(jsonPath("$.por_pagamento[0].quantidade").value(1))
                .andExpect(jsonPath("$.por_pagamento[1].forma").value("financiamento"))
                .andExpect(jsonPath("$.por_pagamento[1].quantidade").value(0))
                .andExpect(jsonPath("$.por_pagamento[2].forma").value("consorcio"))
                .andExpect(jsonPath("$.por_pagamento[2].quantidade").value(0));
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    void gerente_semParametros_200() throws Exception {
        mockMvc.perform(get("/api/relatorios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendas").value(0))
                .andExpect(jsonPath("$.ticket_medio").value(0));
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_403() throws Exception {
        mockMvc.perform(get("/api/relatorios")).andExpect(status().isForbidden());
    }

    @Test
    void semLogin_401() throws Exception {
        mockMvc.perform(get("/api/relatorios")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void dataForaDoFormato_400() throws Exception {
        mockMvc.perform(get("/api/relatorios").param("de", "01/09/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").exists());
    }
}
