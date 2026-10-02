package br.com.autosystem.auth;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Matriz de acesso por perfil (card B3), com o filtro de seguranca LIGADO. Verifica os 403/401
// das rotas restritas; o comportamento de negocio das rotas fica nos *ContratoTest (addFilters=false).
@AutoConfigureMockMvc
class AcessoMatrizContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private static final String CONFIG = """
            {"concessionaria":{"nome":"Auto Novo","cnpj":null,"telefone":null,"email":null,"cidade":"Uberlandia","uf":"mg"},
             "comercial":{"comissao_padrao":2.00,"limite_desconto":8.00},
             "financeiro":{"dia_pagamento_comissao":15,"prazo_primeira_parcela":45}}""";

    @Test
    void semLogin_rotaProtegida_retorna401() throws Exception {
        mockMvc.perform(get("/api/veiculos")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_naoAcessaFuncionarios_403() throws Exception {
        mockMvc.perform(get("/api/funcionarios")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_acessaVendedoresAtivos_200() throws Exception {
        mockMvc.perform(get("/api/funcionarios/vendedores-ativos")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_leVeiculos_200() throws Exception {
        mockMvc.perform(get("/api/veiculos")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_naoEscreveVeiculos_403() throws Exception {
        mockMvc.perform(post("/api/veiculos").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_naoAcessaUsuarios_403() throws Exception {
        mockMvc.perform(get("/api/usuarios")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    void gerente_acessaFuncionarios_200() throws Exception {
        mockMvc.perform(get("/api/funcionarios")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    void gerente_naoAlteraConfiguracoes_403() throws Exception {
        mockMvc.perform(put("/api/configuracoes").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIG))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_alteraConfiguracoes_ok() throws Exception {
        mockMvc.perform(put("/api/configuracoes").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIG))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_naoAlteraConfiguracoes_403() throws Exception {
        mockMvc.perform(put("/api/configuracoes").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(CONFIG))
                .andExpect(status().isForbidden());
    }

    // A tela le o limite de desconto e os dados da loja em qualquer perfil; so a escrita e restrita.
    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_leConfiguracoes_200() throws Exception {
        mockMvc.perform(get("/api/configuracoes")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    void gerente_leConfiguracoes_200() throws Exception {
        mockMvc.perform(get("/api/configuracoes")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_acessaUsuarios_200() throws Exception {
        mockMvc.perform(get("/api/usuarios")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_naoAcessaComissoes_403() throws Exception {
        mockMvc.perform(get("/api/comissoes")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    void gerente_acessaComissoes_200() throws Exception {
        mockMvc.perform(get("/api/comissoes")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedor_naoAcessaRelatorios_403() throws Exception {
        mockMvc.perform(get("/api/relatorios")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "GERENTE")
    void gerente_acessaRelatorios_200() throws Exception {
        mockMvc.perform(get("/api/relatorios")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_acessaRelatorios_200() throws Exception {
        mockMvc.perform(get("/api/relatorios")).andExpect(status().isOk());
    }
}
